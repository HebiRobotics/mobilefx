package us.hebi.mobilefx.controls;

import javafx.beans.NamedArg;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Cell;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Loads the controls from FXML like the layout of an app, with their attributes and children
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public class FxmlTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void loadsEachControl() throws Exception {
        var controller = FxTestToolkit.runAndWait(FxmlTest::load);
        for (Field field : Controller.class.getFields()) {
            assertNotNull(field.get(controller), field.getName());
        }
        FxTestToolkit.runAndWait(() -> {
            assertInstanceOf(Label.class, controller.mobileRoot.getContent(), "the default property");
            assertSame(controller.mobileRoot, controller.mobileRoot.getContent().getParent());
            assertEquals(2, controller.carousel.getItems().size());
            assertEquals(Carousel.Layout.HERO, controller.carousel.getLayout());
            assertSame(controller.carousel, controller.pageIndicator.getCarousel());
            assertEquals(2, controller.pageIndicator.getPageCount(), "the carousel's pages");
            assertEquals(ImageRegion.ContentMode.FIT, controller.imageRegion.getContentMode());
            assertEquals(3, controller.pager.getPages().size(), "the default property");
            assertFalse(controller.pager.isPannable());
            assertEquals(3, controller.pagerIndicator.getPageCount(), "the pager's pages");
            assertEquals(ListItem.Accessory.DISCLOSURE, controller.listItem.getAccessory());
            assertEquals("Arm", controller.listItem.getTitleLabel().getText());
            assertEquals("3 modules", controller.listItem.getSubtitleLabel().getText());
            assertEquals("Hot", ((Tag) controller.listItem.getTrailing()).getText());
            assertInstanceOf(Switch.class, controller.switchRow.getTrailing(), "the default property");
            assertTrue(controller.listSection.getStyleClass().contains("sticky"));
            assertEquals("Arm", controller.listGroup.getHeader());
            assertEquals(2, controller.listGroup.getRows().size());
            assertEquals(List.of("A", "B", "C"), controller.sectionIndex.getTitles());
            assertEquals(3, controller.sectionIndex.getChildren().size(), "a label per title");
            assertEquals(Avatar.Size.LARGE, controller.avatar.getSize());
            assertEquals(3, controller.avatarGroup.getAvatars().size(), "the default property");
            assertEquals(2, controller.avatarGroup.getChildren().size(), "one and the count");
            assertEquals(10, controller.rangeSlider.getLow());
            assertEquals(20, controller.rangeSlider.getHigh());
            assertEquals(Joystick.Axis.HORIZONTAL, controller.joystick.getAxis());
            assertEquals(0.2, controller.joystick.getDeadZone());
            assertTrue(controller.skeleton.isLoading());
            assertInstanceOf(Label.class, controller.skeleton.getContent(), "the default property");
            assertEquals("Search", controller.searchBar.getPromptText());
            assertEquals(1, controller.searchBar.getActions().size(), "the default property");
            assertEquals(3, controller.segmentedControl.getSegments().size());
            assertSame(controller.segmentedControl.getToggleGroup(), controller.segmentedControl.getSegments().get(2).getToggleGroup());
            assertTrue(controller.segmentedControl.getSegments().get(1).isSelected(), "the index from before its segments");
            assertTrue(controller.switchButton.isSelected());
            assertTrue(controller.timePicker.isUse24Hour());
            assertEquals(5, controller.timePicker.getMinuteStep());
            assertEquals(List.of("Small", "Medium", "Large"), controller.wheelPicker.getItems());
        });
    }

    @FxTest
    public void buttonsCallTheController() {
        var controller = FxTestToolkit.runAndWait(FxmlTest::load);
        FxTestToolkit.runAndWait(() -> {
            assertEquals(Icons.REFRESH, controller.iconButton.getIcon());
            assertEquals("Refresh", controller.iconButton.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertTrue(controller.floatingActionButton.getStyleClass().contains("extended"), "with a text");
            assertTrue(controller.floatingActionButton.getStyleClass().contains("large"));
            assertNotNull(controller.assistChip.getGraphic());

            var events = new ArrayList<String>();
            controller.iconButton.addEventHandler(ActionEvent.ACTION, event -> events.add("icon"));

            controller.iconButton.executeAccessibleAction(AccessibleAction.FIRE);
            controller.floatingActionButton.fire();
            controller.assistChip.fire();
            // the close button is in the graphic, which is only a child of the chip once it has a skin
            controller.inputChip.getGraphic().lookup(".close").executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(List.of("refresh", "record", "assist", "close"), controller.actions);
            assertEquals(List.of("icon"), events, "an ActionEvent for a listener besides onAction");
        });
    }

    @FxTest
    public void takesAnAppsOwnIcons() {
        var controller = FxTestToolkit.runAndWait(FxmlTest::load);
        FxTestToolkit.runAndWait(() -> {
            var button = controller.appIconButton;
            assertEquals(AppIcons.ROBOT, button.getIcon());
            assertNotNull(button.lookup(".app-icon"));
            assertEquals("Robot", button.queryAccessibleAttribute(AccessibleAttribute.TEXT));

            var shell = new Shell();
            shell.addTab("Robots", AppIcons.ROBOT, new Page("Robots", new Label("None")));
            assertNotNull(shell.lookup(".tab-bar .app-icon"), "in the tab bar");
            assertInstanceOf(Circle.class, new EmptyState(AppIcons.ROBOT, "No robots", "").getChildren().getFirst());
        });
    }

    @FxTest
    public void barsTakeTheirActions() {
        var controller = FxTestToolkit.runAndWait(FxmlTest::load);
        FxTestToolkit.runAndWait(() -> {
            var bar = controller.topBar;
            assertEquals("Devices", bar.getTitle());
            assertEquals(TopAppBar.TitleSize.LARGE, bar.getTitleSize());
            assertEquals(Icons.BACK, ((IconButton) bar.getNavigationIcon()).getIcon());
            assertSame(bar.getNavigationIcon(), bar.lookup(".navigation > .icon-button"));
            assertEquals(2, bar.getActions().size());
            assertEquals(bar.getActions(), shownActions(bar));

            bar.setFabAction(new IconButton(Icons.ADD, () -> {
            }));
            bar.getActions().remove(0);
            assertEquals(1, bar.getActions().size(), "the FAB's action is not one of the app's");
            assertEquals(2, shownActions(bar).size(), "it stays last");
            bar.setNavigationIcon(null);
            assertTrue(((Parent) bar.lookup(".navigation")).getChildrenUnmodifiable().isEmpty());

            assertEquals(2, controller.bottomAppBar.getActions().size());
            assertEquals(3, ((Parent) controller.bottomAppBar.lookup(".items")).getChildrenUnmodifiable().size(), "and the space between them");
            assertEquals(Orientation.VERTICAL, controller.floatingToolbar.getOrientation());
            assertEquals(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS, controller.floatingToolbar.getScrollBehavior());
            assertEquals(2, controller.floatingToolbar.getItems().size());
        });
    }

    @FxTest
    public void textHoldersShowTheirText() {
        var controller = FxTestToolkit.runAndWait(FxmlTest::load);
        FxTestToolkit.runAndWait(() -> {
            assertTrue(controller.tag.getStyleClass().containsAll(List.of("tag", "warning")));
            controller.tag.setKind(Tag.Kind.OK);
            assertTrue(controller.tag.getStyleClass().contains("ok"));
            assertFalse(controller.tag.getStyleClass().contains("warning"), "one kind at a time");
            assertTrue(controller.chip.isSelected());
            assertNotNull(controller.chip.getGraphic(), "the check");

            var empty = controller.emptyState;
            assertEquals(3, empty.getChildren().size(), "icon, title and text");
            assertEquals("No devices", ((Label) empty.lookup(".title")).getText());
            assertEquals("Devices on the network show here", ((Label) empty.lookup(".text")).getText());

            assertEquals("Address", controller.formField.getLabel());
            assertEquals("Address", controller.formField.getEditor().getPromptText());
            assertEquals(" 10.0.0.2 ", controller.formField.getEditor().getText());
            assertEquals(" 10.0.0.2 ", controller.formField.getText(), "as typed");
            assertEquals(Icons.SEARCH, controller.formField.getLeadingIcon());

            assertEquals(4, controller.oneTimeCodeField.lookupAll(".box").size());
            controller.oneTimeCodeField.setCode("1234");
            assertEquals(List.of("complete"), controller.actions);

            assertEquals("Saved", ((Label) controller.snackbar.lookup(".message")).getText());
            assertEquals(Duration.seconds(10), controller.snackbar.getDuration());
            assertEquals("Undo", ((Label) controller.snackbar.lookup(".action")).getText());
            assertNotNull(controller.snackbar.lookup(".dismiss"));
            controller.snackbar.getOnAction().handle(null);
            assertEquals(List.of("complete", "undo"), controller.actions);
        });
    }

    @FxTest
    public void fieldsTakeTheirInputTraits() {
        var controller = FxTestToolkit.runAndWait(FxmlTest::load);
        FxTestToolkit.runAndWait(() -> {
            assertEquals(InputTraits.KeyboardType.NUMBER, InputTraits.getKeyboardType(controller.traitsField));
            assertEquals(InputTraits.ReturnKey.NEXT, InputTraits.getReturnKey(controller.traitsField));
            assertEquals(false, InputTraits.getAutocorrect(controller.traitsField));
            assertEquals(InputTraits.Capitalization.WORDS, InputTraits.getCapitalization(controller.traitsField));
            assertEquals(InputTraits.ContentType.POSTAL_CODE, InputTraits.getContentType(controller.traitsField));
            assertEquals(false, InputTraits.getKeyboardDoneBar(controller.traitsField));
        });
    }

    @FxTest
    public void overlaysTakeTheirContent() {
        var controller = FxTestToolkit.runAndWait(FxmlTest::load);
        FxTestToolkit.runAndWait(() -> {
            var header = (Parent) controller.actionSheet.lookup(".header");
            assertEquals(2, header.getChildrenUnmodifiable().size(), "title and message");
            assertEquals("Not now", ((Label) controller.actionSheet.lookup(".cancel")).getText());
            controller.actionSheet.setMessage(null);
            assertEquals(1, header.getChildrenUnmodifiable().size());
            controller.actionSheet.setTitle(null);
            assertNull(controller.actionSheet.lookup(".header"), "no header without either");

            var sheet = controller.bottomSheet;
            assertEquals("Add robot", ((Label) sheet.lookup(".title")).getText());
            assertEquals("Scanning the network", ((Label) sheet.getChildren().getLast()).getText(), "below the title");

            var side = controller.sideSheet;
            assertEquals("Filters", side.getTitle());
            assertSame(side.lookup(".body"), side.getContent().getParent());
            assertInstanceOf(VBox.class, controller.popover.getContent());
            assertSame(controller.photoViewer.lookup(".top-bar"), controller.photoViewer.getTopBar().getParent());

            var drawer = controller.navigationDrawer;
            var body = (Parent) drawer.lookup(".body");
            assertEquals("Destinations", ((Label) drawer.lookup(".headline")).getText());
            drawer.addItem("Devices", Icons.SEARCH, () -> {
            });
            assertSame(drawer.getContent(), body.getChildrenUnmodifiable().getLast(), "below the items");
            assertSame(drawer.lookup("#drawer-devices"), body.getChildrenUnmodifiable().get(1));
            drawer.setTitle(null);
            assertFalse(drawer.lookup(".headline").isManaged(), "no headline without a title");

            var swipe = controller.swipeRow;
            assertInstanceOf(ListItem.class, swipe.getRow());
            assertSame(swipe, swipe.getRow().getParent());
            assertEquals(2, swipe.getChildren().size(), "the actions behind the row");

            var pane = controller.sceneDialog.getDialogPane();
            assertSame(controller.sceneDialog, pane.getParent());
            assertEquals(2, pane.getButtonTypes().size());
            assertNotNull(((Button) pane.lookupButton(ButtonType.OK)).getOnAction(), "closes the dialog");
            assertEquals(DatePickerDialog.DisplayMode.INPUT, controller.datePickerDialog.getDisplayMode());
            assertEquals(TimePickerDialog.DisplayMode.INPUT, controller.timePickerDialog.getDisplayMode());
            assertTrue(controller.timePickerDialog.isUse24Hour());
        });
    }

    @FxTest
    public void declaresEveryControl() throws Exception {
        var loader = FxTestToolkit.runAndWait(() -> loader(new Controller()));
        var declared = new TreeSet<String>();
        for (Object value : loader.getNamespace().values()) {
            if (value instanceof Node && value.getClass().getPackage() == MobileRoot.class.getPackage()) {
                declared.add(value.getClass().getName());
            }
        }
        var controls = new TreeSet<String>();
        for (Class<?> control : publicControls()) {
            controls.add(control.getName());
        }
        assertEquals(controls, declared, "a new control is declared in controls.fxml too");
    }

    @FxTest
    public void styledAndLaidOutByTheTheme() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            Parent root = FxTestToolkit.runAndWait(() -> loader(new Controller()).getRoot());
            FxTestToolkit.runAndWait(() -> {
                var scene = new Scene(new ScrollPane(root), 393, 852);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                for (Node node : root.getChildrenUnmodifiable()) {
                    if (node instanceof Control control) {
                        assertNotNull(control.getSkin(), platform + " " + control.getClass().getSimpleName());
                    }
                    assertTrue(node.getLayoutBounds().getWidth() > 0, platform + " " + node.getClass().getSimpleName());
                }
            });
        }
    }

    @FxTest
    public void registeredForNativeImage() throws Exception {
        String metadata;
        try (var in = MobileRoot.class.getResourceAsStream("/META-INF/native-image/reachability-generated/us.hebi.mobile/mobilefx-controls/reflect-config.json")) {
            metadata = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        var registered = new TreeSet<String>();
        var entries = Pattern.compile("\"typeReachable\"\\s*:\\s*\"us\\.hebi\\.mobilefx\\.controls\\.MobileFxml\"\\s*}\\s*,\\s*\"name\"\\s*:\\s*\"([^\"]+)\"").matcher(metadata);
        while (entries.find()) {
            registered.add(entries.group(1));
        }
        var expected = new TreeSet<String>();
        for (Class<?> control : publicControls()) {
            expected.add(control.getName());
            // FXML converts attributes to enums with their valueOf method. This includes the enums of the package, and
            // enums of JavaFX for properties that the control declares itself, such as the SelectionMode of
            // SegmentedControl.
            for (Method setter : control.getMethods()) {
                var types = setter.getParameterTypes();
                if (setter.getName().startsWith("set") && types.length == 1 && types[0].isEnum()
                        && (types[0].getPackage() == MobileRoot.class.getPackage() || setter.getDeclaringClass() == control)) {
                    expected.add(types[0].getName());
                }
            }
        }
        expected.add(Icons.class.getName()); // <Icons fx:constant="..."/>
        expected.add(Styles.class.getName()); // <styleClass><Styles fx:constant="..."/></styleClass>
        // <TextField InputTraits.keyboardType="NUMBER"/>, through its static setters and the values of its enums
        expected.add(InputTraits.class.getName());
        for (Class<?> values : InputTraits.class.getClasses()) {
            expected.add(values.getName());
        }
        // <ListView ListReorder.reorderable="true"/> and the other static setters of a node
        expected.add(ListReorder.class.getName());
        expected.add(Menus.class.getName());
        expected.add(RichTooltip.class.getName()); // <tooltip><RichTooltip title="..."/></tooltip>
        expected.add(Orientation.class.getName()); // <FloatingToolbar orientation="VERTICAL"/>, a setter of ToolBar
        assertEquals(expected, registered);
    }

    // FXML needs a constructor without arguments or with only named ones. NativeView has neither, since it takes the
    // view of the platform.
    private static boolean fxmlConstructs(Class<?> type) {
        return Arrays.stream(type.getConstructors()).anyMatch(constructor -> Arrays.stream(constructor.getParameterAnnotations())
                .allMatch(annotations -> Arrays.stream(annotations).anyMatch(NamedArg.class::isInstance)));
    }

    // The public Node classes of the package that a file can declare. They are looked up on the class path, so new ones
    // are included automatically.
    static List<Class<?>> publicControls() throws Exception {
        var controls = new ArrayList<Class<?>>();
        var directory = Path.of(MobileRoot.class.getResource("MobileRoot.class").toURI()).getParent();
        try (var files = Files.list(directory)) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".class") || name.contains("$")) {
                    continue;
                }
                String className = MobileRoot.class.getPackageName() + "." + name.substring(0, name.length() - ".class".length());
                var type = Class.forName(className, false, MobileRoot.class.getClassLoader());
                if (Modifier.isPublic(type.getModifiers()) && !Modifier.isAbstract(type.getModifiers())
                        && Node.class.isAssignableFrom(type) && fxmlConstructs(type)
                        // a cell such as ListItemCell comes from the cell factory of a ListView, not from a file
                        && !Cell.class.isAssignableFrom(type)) {
                    controls.add(type);
                }
            }
        }
        return controls;
    }

    // without the hidden overflow button
    private static List<Node> shownActions(TopAppBar bar) {
        return ((Parent) bar.lookup(".actions")).getChildrenUnmodifiable().stream().filter(Node::isVisible).toList();
    }

    private static Controller load() throws IOException {
        var controller = new Controller();
        loader(controller);
        return controller;
    }

    private static FXMLLoader loader(Controller controller) throws IOException {
        var loader = new FXMLLoader(FxmlTest.class.getResource("controls.fxml"));
        loader.setController(controller);
        loader.load();
        return loader;
    }

    public static class Controller {
        public MobileRoot mobileRoot;
        public Shell shell;
        public CalendarView calendarView;
        public Carousel carousel;
        public PageIndicator pageIndicator;
        public ImageRegion imageRegion;
        public Pager pager;
        public PageIndicator pagerIndicator;
        public ColorGridPicker colorGrid;
        public ListItem listItem;
        public ListItem switchRow;
        public ListSection listSection;
        public ListGroup listGroup;
        public SectionIndex sectionIndex;
        public Avatar avatar;
        public AvatarGroup avatarGroup;
        public NavigationDrawer navigationDrawer;
        public RangeSlider rangeSlider;
        public Joystick joystick;
        public Skeleton skeleton;
        public SearchBar searchBar;
        public SegmentedControl segmentedControl;
        public Switch switchButton;
        public TimePicker timePicker;
        public WheelDatePicker wheelDatePicker;
        public WheelPicker<String> wheelPicker;
        public IconButton iconButton;
        public FloatingActionButton floatingActionButton;
        public AssistChip assistChip;
        public InputChip inputChip;
        public IconButton appIconButton;
        public TopAppBar topBar;
        public BottomAppBar bottomAppBar;
        public FloatingToolbar floatingToolbar;
        public Tag tag;
        public Card card;
        public FilterChip chip;
        public EmptyState emptyState;
        public FormField formField;
        public TextField traitsField;
        public OneTimeCodeField oneTimeCodeField;
        public Snackbar snackbar;
        public ActionSheet actionSheet;
        public BottomSheet bottomSheet;
        public SideSheet sideSheet;
        public Popover popover;
        public PhotoViewer photoViewer;
        public SwipeRow swipeRow;
        public SceneDialog sceneDialog;
        public DatePickerDialog datePickerDialog;
        public TimePickerDialog timePickerDialog;

        final List<String> actions = new ArrayList<>();

        public void refresh() {
            actions.add("refresh");
        }

        public void record() {
            actions.add("record");
        }

        public void assist() {
            actions.add("assist");
        }

        public void close() {
            actions.add("close");
        }

        public void complete() {
            actions.add("complete");
        }

        public void undo() {
            actions.add("undo");
        }
    }

}
