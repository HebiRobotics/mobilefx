package us.hebi.mobilefx.host;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Pagination;
import javafx.scene.control.MenuButton;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.host.AccessibleTree.Element;
import us.hebi.mobilefx.host.AccessibleTree.Kind;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What a screen reader gets from a scene: one element per control in the order of the scene graph, with the role, the
 * text, and the state from JavaFX. The parts of a skin are left out, and so is everything that is hidden or scrolled
 * out of a list. Also tests what a double tap does.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class AccessibleTreeTest {

    @BeforeAll
    public static void startFx() throws Exception {
        System.setProperty("glass.platform", "Headless");
        // the words a reader gets are the English ones
        Locale.setDefault(Locale.ENGLISH);
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        started.await();
        Platform.setImplicitExit(false);
    }

    @AfterEach
    public void hideStage() {
        onFx(() -> {
            if (stage != null) {
                stage.hide();
            }
            return null;
        });
    }

    @Test
    public void oneElementPerControlInOrder() {
        List<Element> elements = onFx(() -> {
            var on = new ToggleButton();
            on.getStyleClass().add("switch");
            on.setSelected(true);
            var name = new TextField("Ada");
            name.setPromptText("Name");
            var close = new Region();
            close.setAccessibleRole(AccessibleRole.BUTTON);
            close.setAccessibleText("Close");
            close.setPrefSize(48, 48);
            var list = new ListView<>(FXCollections.observableArrayList("First", "Second", "Third"));
            list.setPrefHeight(200);
            show(new VBox(new Label("Settings"), new Button("Save"), on, name, list, close));
            return new AccessibleTree().build();
        });
        assertEquals(List.of(Kind.TEXT, Kind.BUTTON, Kind.SWITCH, Kind.TEXT_FIELD, Kind.LIST_ITEM, Kind.LIST_ITEM, Kind.LIST_ITEM, Kind.BUTTON),
                elements.stream().map(Element::kind).toList(), "a button's label is not an element of its own");
        assertEquals(List.of("Settings", "Save", "", "Name", "First", "Second", "Third", "Close"),
                elements.stream().map(Element::label).toList());
        assertEquals("Ada", elements.get(3).value(), "a field says its text as the value, its prompt as the label");
        assertTrue((elements.get(2).flags() & AccessibleTree.SELECTED) != 0, "the switch is on");
        assertTrue(elements.get(1).bounds().getHeight() > 0);
        assertTrue(elements.get(1).bounds().getMinY() < elements.get(2).bounds().getMinY(), "on the screen where they are");
    }

    @Test
    public void onlyWhatShows() {
        List<Element> elements = onFx(() -> {
            var hidden = new Button("Hidden");
            hidden.setVisible(false);
            var disabled = new Button("Disabled");
            disabled.setDisable(true);
            var password = new PasswordField();
            password.setText("secret");
            var rows = FXCollections.<String>observableArrayList();
            for (int i = 1; i <= 50; i++) {
                rows.add("Row " + i);
            }
            var list = new ListView<>(rows);
            list.setPrefHeight(120);
            list.setMaxHeight(120);
            show(new VBox(hidden, disabled, password, list, new Label("")));
            return new AccessibleTree().build();
        });
        assertEquals("Disabled", elements.getFirst().label());
        assertTrue((elements.getFirst().flags() & AccessibleTree.DISABLED) != 0);
        assertEquals("\u2022".repeat(6), elements.get(1).value(), "a password is not read out");
        var rows = elements.stream().filter(element -> element.kind() == Kind.LIST_ITEM).toList();
        assertTrue(rows.size() >= 3 && rows.size() < 10, "the rows in the list's viewport: " + rows.size());
        assertEquals("Row 1", rows.getFirst().label());
        double listBottom = rows.getFirst().bounds().getMinY() + 120;
        assertTrue(rows.getLast().bounds().getMaxY() <= listBottom, "the last row is cut at the list's edge");
        assertTrue(elements.stream().noneMatch(element -> element.kind() == Kind.TEXT), "an empty label says nothing");
    }

    // the pages below the pushed one stay in the scene but are hidden, so a reader only swipes through the shown page
    @Test
    public void nothingOfThePagesUnderThePushedOne() {
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            List<String> labels = onFx(() -> {
                var shell = new Shell(new Page("Root", new VBox(new Button("Under"))));
                var root = new MobileRoot(shell);
                show(root);
                root.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.getScene().getPreferences().setReducedMotion(true);
                root.applyCss();
                root.layout();
                assertTrue(new AccessibleTree().build().stream().anyMatch(element -> element.label().equals("Under")), platform + " read before the push");
                shell.push(new Page("Pushed", new VBox(new Button("Over"))));
                FxTestToolkit.waitForIdle();
                root.applyCss();
                root.layout();
                return new AccessibleTree().build().stream().map(Element::label).toList();
            });
            assertTrue(labels.contains("Over"), platform + " " + labels);
            assertFalse(labels.contains("Under"), platform + " " + labels);
            assertFalse(labels.contains("Root"), platform + " no title of the page under it: " + labels);
        }
    }

    @Test
    public void nativeViewAsOneElementInOrder() {
        List<List<Element>> trees = onFx(() -> {
            var camera = MobileFx.createNativeView(NativeViewHandle.of(7));
            camera.setAccessibleText("Camera");
            camera.setPrefSize(100, 80);
            var shell = new Shell(new Page("Root", new VBox(new Button("Before"), camera, new Button("After"))));
            var root = new MobileRoot(shell);
            show(root);
            root.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            root.getScene().getPreferences().setReducedMotion(true);
            root.applyCss();
            root.layout();
            var before = new AccessibleTree().build();
            shell.push(new Page("Pushed", new VBox(new Button("Over"))));
            FxTestToolkit.waitForIdle();
            root.applyCss();
            root.layout();
            return List.of(before, new AccessibleTree().build());
        });
        var shown = trees.getFirst().stream().filter(element -> element.kind() != Kind.TEXT).toList();
        assertEquals(List.of(Kind.BUTTON, Kind.NATIVE, Kind.BUTTON), shown.stream().map(Element::kind).toList());
        assertEquals("Camera", shown.get(1).label());
        assertEquals("7", shown.get(1).value(), "the host finds its view by the handle's id");
        assertEquals(0, shown.get(1).flags(), "read as one element");
        assertTrue(trees.getLast().stream().noneMatch(element -> element.kind() == Kind.NATIVE), "not under the pushed page");
    }

    // buttons that float over a map come before the content of the map, like in the Maps demo
    @Test
    public void nativeViewAfterWhatLiesOverIt() {
        List<Element> elements = onFx(() -> {
            var map = MobileFx.createNativeView(NativeViewHandle.of(7));
            map.setAccessibleText("Map");
            map.setNativeAccessibility(true);
            map.setPrefSize(200, 300);
            var overlay = new BorderPane(null, new Button("Top"), null, new Button("Bottom"), null);
            overlay.setPickOnBounds(false);
            var root = new VBox(new StackPane(map, overlay), new Button("Below"));
            show(root);
            root.applyCss();
            root.layout();
            return new AccessibleTree().build();
        });
        var shown = elements.stream().filter(element -> element.kind() != Kind.TEXT).toList();
        assertEquals(List.of("Top", "Bottom", "Map", "Below"), shown.stream().map(Element::label).toList());
        assertEquals(AccessibleTree.NATIVE_CONTENT, shown.get(2).flags(), "the reader enters the map");
    }

    @Test
    public void noScrollBars() {
        List<Element> elements = onFx(() -> {
            var lines = new VBox();
            for (int i = 1; i <= 30; i++) {
                lines.getChildren().add(new Label("Line " + i));
            }
            var scroll = new ScrollPane(lines);
            scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.ALWAYS);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.ALWAYS);
            scroll.setPrefHeight(200);
            show(new VBox(scroll));
            return new AccessibleTree().build();
        });
        assertFalse(elements.isEmpty());
        assertEquals(List.of(Kind.TEXT), elements.stream().map(Element::kind).distinct().toList(), "the lines and no bar or its buttons");
    }

    @Test
    public void childrenAsTheParentSaysThem() {
        List<Element> elements = onFx(() -> {
            var dialog = new Button("OK");
            var root = new StackPane(new Button("Page"), dialog) {
                @Override
                public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                    return attribute == AccessibleAttribute.CHILDREN ? FXCollections.observableArrayList(dialog)
                            : super.queryAccessibleAttribute(attribute, parameters);
                }
            };
            show(root);
            return new AccessibleTree().build();
        });
        assertEquals(List.of("OK"), elements.stream().map(Element::label).toList(), "the page below a modal dialog is not read");
    }

    @Test
    public void switchByItsRoleDescription() {
        List<Element> elements = onFx(() -> {
            var row = new HBox(new Label("Wi-Fi")) {
                @Override
                public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                    return attribute == AccessibleAttribute.ROLE_DESCRIPTION ? "switch" : super.queryAccessibleAttribute(attribute, parameters);
                }
            };
            row.setAccessibleRole(AccessibleRole.TOGGLE_BUTTON);
            row.setAccessibleText("Wi-Fi");
            show(new VBox(row));
            return new AccessibleTree().build();
        });
        assertEquals(List.of(Kind.SWITCH), elements.stream().map(Element::kind).toList());
        assertEquals("Wi-Fi", elements.getFirst().label());
    }

    @Test
    public void pickersSayTheirChoiceOnce() {
        List<Element> elements = onFx(() -> {
            var named = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two"));
            named.setAccessibleText("Page");
            named.getSelectionModel().select(1);
            var unnamed = new ComboBox<>(FXCollections.observableArrayList("Apple", "Cherry"));
            unnamed.getSelectionModel().select(1);
            var settings = new MenuButton(null, new Region());
            settings.setAccessibleText("Settings");
            show(new VBox(named, unnamed, settings));
            return new AccessibleTree().build();
        });
        assertEquals(List.of("Page", "Cherry", "Settings"), elements.stream().map(Element::label).toList());
        assertEquals(List.of("Two", "", ""), elements.stream().map(Element::value).toList(), "a menu button has no value");
    }

    @Test
    public void aLabelNamesItsField() {
        List<Element> elements = onFx(() -> {
            var name = new Label("Name");
            var field = new TextField("Arm");
            name.setLabelFor(field);
            var hidden = new Label("Hidden field");
            var gone = new TextField();
            gone.setVisible(false);
            hidden.setLabelFor(gone);
            show(new VBox(name, field, hidden, gone));
            return new AccessibleTree().build();
        });
        assertEquals(List.of(Kind.TEXT_FIELD, Kind.TEXT), elements.stream().map(Element::kind).toList(), "the name once, as the field's label");
        assertEquals(List.of("Name", "Hidden field"), elements.stream().map(Element::label).toList());
        assertEquals("Arm", elements.getFirst().value());
    }

    @Test
    public void rowsKnowTheirPlaceAndScroll() {
        var tree = new AccessibleTree();
        var builds = onFx(() -> {
            var rows = FXCollections.<String>observableArrayList();
            for (int i = 1; i <= 50; i++) {
                rows.add("Row " + i);
            }
            var list = new ListView<>(rows);
            list.setPrefHeight(240);
            show(new VBox(list));
            var first = tree.build();
            AccessibleTree.scrollForward(first.getFirst());
            list.layout();
            var second = tree.build();
            AccessibleTree.scrollBackward(second.getFirst());
            list.layout();
            return List.of(first, second, tree.build());
        });
        var first = builds.get(0);
        assertEquals(0, first.getFirst().index());
        assertEquals(50, first.getFirst().count(), "row 1 of 50");
        assertEquals(1, first.get(1).index());
        assertEquals(AccessibleTree.SCROLLS_FORWARD, first.getFirst().flags() & (AccessibleTree.SCROLLS_FORWARD | AccessibleTree.SCROLLS_BACKWARD),
                "at the top it scrolls down only");
        int lastShown = first.getLast().index();
        var second = builds.get(1);
        int now = second.getFirst().index();
        assertTrue(now == lastShown || now == lastShown + 1, "a page on, no row skipped: " + lastShown + " then " + now);
        assertTrue((second.getFirst().flags() & AccessibleTree.SCROLLS_BACKWARD) != 0);
        assertEquals(0, builds.get(2).getFirst().index(), "and back: " + builds.get(1).stream().map(Element::index).toList() + " then " + builds.get(2).stream().map(Element::index).toList());
    }

    @Test
    public void aListKeepsItsPlaceInAScrollPane() {
        List<Element> elements = onFx(() -> {
            var list = new ListView<>(FXCollections.observableArrayList("First", "Second"));
            list.setPrefHeight(120);
            show(new VBox(new ScrollPane(new VBox(new Label("Above"), list, new Label("Below")))));
            return new AccessibleTree().build();
        });
        assertEquals(List.of("Above", "First", "Second", "Below"), elements.stream().map(Element::label).toList());
    }

    @Test
    public void scrollPaneScrollsAPage() {
        var tree = new AccessibleTree();
        var builds = onFx(() -> {
            var lines = new VBox();
            for (int i = 1; i <= 40; i++) {
                var line = new Label("Line " + i);
                line.setMinHeight(30);
                lines.getChildren().add(line);
            }
            var scroll = new ScrollPane(lines);
            scroll.setPrefHeight(300);
            show(new VBox(scroll));
            var first = tree.build();
            AccessibleTree.scrollForward(first.getFirst());
            scroll.layout();
            return List.of(first, tree.build());
        });
        var first = builds.get(0).stream().map(Element::label).toList();
        var second = builds.get(1).stream().map(Element::label).toList();
        assertEquals("Line 1", first.getFirst());
        assertEquals(-1, builds.get(0).getFirst().index(), "lines are not a list's rows");
        assertTrue(second.contains(first.getLast()) || second.contains("Line " + (first.size() + 1)), "about a page on: " + first + " then " + second);
        assertFalse(second.contains("Line 1"));
        assertFalse(second.contains("Line 40"), "not to the end: " + second);
    }

    @Test
    public void headingByItsRoleDescription() {
        List<Element> elements = onFx(() -> {
            var title = new Label("Modules");
            title.setAccessibleRoleDescription("heading");
            show(new VBox(title, new Label("Arm")));
            return new AccessibleTree().build();
        });
        assertEquals(List.of(AccessibleTree.HEADING, 0), elements.stream().map(element -> element.flags() & AccessibleTree.HEADING).toList());
    }

    @Test
    public void liveByItsRoleDescription() {
        List<Element> elements = onFx(() -> {
            var message = new Label("Arm deleted");
            message.setAccessibleRoleDescription("live");
            show(new VBox(message, new Label("Arm")));
            return new AccessibleTree().build();
        });
        assertEquals(List.of(AccessibleTree.LIVE, 0), elements.stream().map(element -> element.flags() & AccessibleTree.LIVE).toList());
    }

    @Test
    public void pagesAsOneAdjustable() {
        var builds = onFx(() -> {
            var pages = new Pagination(3);
            pages.setPageFactory(page -> new Label("Page " + (page + 1)));
            show(new VBox(pages));
            var tree = new AccessibleTree();
            var first = tree.build();
            var control = first.getLast();
            AccessibleTree.increment(control.node());
            AccessibleTree.increment(control.node());
            AccessibleTree.increment(control.node());
            var last = tree.build();
            AccessibleTree.decrement(control.node());
            return List.of(first, last, tree.build());
        });
        var first = builds.getFirst();
        assertEquals(List.of(Kind.TEXT, Kind.SPINNER), first.stream().map(Element::kind).toList(), "the page, then no dots, arrows or page number");
        assertEquals("Page", first.getLast().label());
        assertEquals(List.of("1 of 3", "3 of 3", "2 of 3"), builds.stream().map(build -> build.getLast().value()).toList(),
                "a swipe up turns the page, not past the last");
        assertTrue(first.getLast().bounds().getMinY() > first.getFirst().bounds().getMinY(), "where the dots are, below the page");
    }

    @Test
    public void everyLanguageHasEveryWord() throws Exception {
        Path dir = Path.of(AccessibleTree.class.getResource("Messages.properties").toURI()).getParent();
        var english = words(dir.resolve("Messages.properties"));
        List<Path> languages;
        try (Stream<Path> files = Files.list(dir)) {
            languages = files.filter(file -> file.getFileName().toString().matches("Messages_\\w+\\.properties")).toList();
        }
        assertTrue(languages.size() >= 30, languages.toString());
        for (Path language : languages) {
            var words = words(language);
            assertEquals(english.stringPropertyNames(), words.stringPropertyNames(), language.toString());
            assertTrue(String.format(words.getProperty("page.position"), 2, 3).contains("3"), language.toString());
        }
    }

    @Test
    public void idsStayWithTheirNodes() {
        var tree = new AccessibleTree();
        List<List<Integer>> builds = onFx(() -> {
            var first = new Button("First");
            var second = new Button("Second");
            var box = new VBox(first, second);
            show(box);
            var before = tree.build().stream().map(Element::id).toList();
            box.getChildren().add(0, new Button("Added"));
            box.applyCss();
            box.layout();
            var after = tree.build().stream().map(Element::id).toList();
            return List.of(before, after);
        });
        assertEquals(builds.get(0), builds.get(1).subList(1, 3));
        assertFalse(builds.get(0).contains(builds.get(1).getFirst()));
    }

    @Test
    public void doubleTapActs() {
        var fired = new AtomicInteger();
        var chosen = new AtomicInteger(-1); // the selected row when the list fired
        var results = onFx(() -> {
            var on = new ToggleButton();
            on.getStyleClass().add("switch");
            var list = new ListView<>(FXCollections.observableArrayList("First", "Second")) {
                @Override
                public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                    if (action == AccessibleAction.FIRE) {
                        chosen.set(getSelectionModel().getSelectedIndex());
                    }
                    super.executeAccessibleAction(action, parameters);
                }
            };
            list.setPrefHeight(100);
            var close = new Region() {
                @Override
                public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                    if (action == AccessibleAction.FIRE) {
                        fired.incrementAndGet();
                    }
                }
            };
            close.setAccessibleRole(AccessibleRole.BUTTON);
            close.setAccessibleText("Close");
            close.setPrefSize(48, 48);
            show(new VBox(new Button("Elsewhere"), on, list, close));
            var tree = new AccessibleTree();
            for (Element element : tree.build()) {
                if (!element.label().equals("First") && !element.label().equals("Elsewhere")) {
                    AccessibleTree.activate(element.node(), element.kind());
                }
            }
            return List.of(on.isSelected(), list.getSelectionModel().getSelectedIndex());
        });
        assertEquals(List.of(true, 1), results, "the switch is on, the row selected");
        assertEquals(1, chosen.get(), "the list fires after its row is selected, which closes a combo box's list");
        assertEquals(1, fired.get(), "a node of the app that has a role fires");

        boolean focused = onFx(() -> {
            var name = new TextField();
            show(new VBox(new Button("Elsewhere"), name));
            var field = new AccessibleTree().build().get(1);
            AccessibleTree.activate(field.node(), field.kind());
            return name.isFocused();
        });
        assertTrue(focused, "a text field takes the focus");

        boolean shown = onFx(() -> {
            var pages = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two"));
            pages.getSelectionModel().selectFirst();
            show(new VBox(pages));
            var picker = new AccessibleTree().build().getFirst();
            AccessibleTree.activate(picker.node(), picker.kind());
            return pages.isShowing();
        });
        assertTrue(shown, "a choice box opens its menu");

        var text = new Label("Static") {
            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                fired.incrementAndGet();
            }
        };
        onFx(() -> {
            show(new VBox(text));
            var element = new AccessibleTree().build().getFirst();
            AccessibleTree.activate(element.node(), element.kind());
            return null;
        });
        assertEquals(1, fired.get(), "a text does nothing");
    }

    @Test
    public void disabledElementsStay() {
        var fired = new AtomicInteger();
        var results = onFx(() -> {
            var save = new Region() {
                @Override
                public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                    fired.incrementAndGet();
                }
            };
            save.setAccessibleRole(AccessibleRole.BUTTON);
            save.setAccessibleText("Save");
            save.setPrefSize(48, 48);
            var volume = new Slider(0, 100, 50);
            var box = new VBox(save, volume);
            box.setDisable(true);
            show(box);
            for (Element element : new AccessibleTree().build()) {
                AccessibleTree.activate(element.node(), element.kind());
                AccessibleTree.increment(element.node());
            }
            return volume.getValue();
        });
        assertEquals(0, fired.get(), "a disabled button does not fire");
        assertEquals(50.0, results, "a disabled slider does not step");
    }

    @Test
    public void aSubmenuRowIsAButton() {
        List<Element> elements = onFx(() -> {
            var more = new Region();
            more.setAccessibleRole(AccessibleRole.MENU);
            more.setAccessibleText("More");
            more.setPrefSize(200, 44);
            show(new VBox(more));
            return new AccessibleTree().build();
        });
        assertEquals(List.of(Kind.BUTTON), elements.stream().map(Element::kind).toList());
        assertEquals("More", elements.getFirst().label());
    }

    @Test
    public void aButtonSaysItsState() {
        List<Element> elements = onFx(() -> {
            var grabber = new Region() {
                @Override
                public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                    return attribute == AccessibleAttribute.VALUE_STRING ? "Half screen" : super.queryAccessibleAttribute(attribute, parameters);
                }
            };
            grabber.setAccessibleRole(AccessibleRole.BUTTON);
            grabber.setAccessibleText("Sheet grabber");
            grabber.setPrefSize(36, 20);
            show(new VBox(grabber, new Button("Done")));
            return new AccessibleTree().build();
        });
        assertEquals(List.of("Sheet grabber", "Done"), elements.stream().map(Element::label).toList());
        assertEquals(List.of("Half screen", ""), elements.stream().map(Element::value).toList(), "the grabber's detent, none for a plain button");
    }

    @Test
    public void spinnerAndWheelAdjustAsOne() {
        var results = onFx(() -> {
            var count = new Spinner<Integer>(1, 10, 3);
            count.setAccessibleText("Count");
            var index = new int[]{0};
            var wheel = new StackPane() {
                @Override
                public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                    return attribute == AccessibleAttribute.VALUE_STRING ? List.of("one", "two").get(index[0])
                            : super.queryAccessibleAttribute(attribute, parameters);
                }

                @Override
                public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                    if (action == AccessibleAction.INCREMENT) {
                        index[0] = 1;
                    }
                }
            };
            wheel.getChildren().addAll(new Label("one"), new Label("two"));
            wheel.setAccessibleRole(AccessibleRole.SPINNER);
            wheel.setAccessibleText("Hour");
            wheel.setPrefSize(100, 100);
            show(new VBox(count, wheel));
            var tree = new AccessibleTree();
            var before = tree.build();
            before.forEach(element -> AccessibleTree.increment(element.node()));
            return List.of(before, tree.build());
        });
        var before = results.get(0);
        assertEquals(List.of(Kind.SPINNER, Kind.SPINNER), before.stream().map(Element::kind).toList(), "no buttons, field or rows of their own");
        assertEquals(List.of("Count", "Hour"), before.stream().map(Element::label).toList());
        assertEquals(List.of("3", "one"), before.stream().map(Element::value).toList());
        assertEquals(List.of("4", "two"), results.get(1).stream().map(Element::value).toList(), "a swipe up steps them");
    }

    @Test
    public void sliderAndProgressInPercent() {
        List<Element> elements = onFx(() -> {
            var volume = new Slider(0, 200, 50);
            volume.setAccessibleText("Volume");
            show(new VBox(volume, new ProgressBar(0.4), new ProgressIndicator()));
            return new AccessibleTree().build();
        });
        var percent = NumberFormat.getPercentInstance(Locale.getDefault(Locale.Category.FORMAT));
        assertEquals(List.of(Kind.SLIDER, Kind.PROGRESS, Kind.PROGRESS), elements.stream().map(Element::kind).toList());
        assertEquals("Volume", elements.get(0).label());
        assertEquals(List.of(percent.format(0.25), percent.format(0.4), ""), elements.stream().map(Element::value).toList());
        assertTrue((elements.get(2).flags() & AccessibleTree.INDETERMINATE) != 0, "a spinning progress has no value");
    }

    @Test
    public void encodedLinePerElement() {
        String encoded = onFx(() -> {
            show(new VBox(new Button("Tab\there"), new Label("Two\nlines")));
            return ScreenReader.encode(new AccessibleTree().build());
        });
        String[] lines = encoded.split("\n");
        assertEquals(2, lines.length);
        String[] fields = lines[0].split("\t", -1);
        assertEquals(12, fields.length);
        assertEquals(List.of("0", "-1", "-1"), List.of(fields).subList(9, 12), "no scroller, not a row");
        assertEquals(String.valueOf(Kind.BUTTON.ordinal()), fields[1]);
        assertEquals("Tab here", fields[7]);
        assertEquals("Two lines", lines[1].split("\t", -1)[7]);
    }

    @Test
    public void escapeAsTheKey() {
        var keys = onFx(() -> {
            var typed = new ArrayList<String>();
            show(new VBox(new Button("Close")));
            stage.getScene().addEventFilter(KeyEvent.ANY, event -> typed.add(event.getEventType() + " " + event.getCode()));
            AccessibleTree.escape(new AccessibleTree().build().getFirst().node());
            return typed;
        });
        assertEquals(List.of("KEY_PRESSED ESCAPE", "KEY_RELEASED ESCAPE"), keys, "the overlay closes as by a keyboard's Escape");
    }

    @Test
    public void describesThePaneOnceForANewPane() {
        var lines = onFx(() -> {
            var volume = new Slider(0, 100, 50);
            var page = new VBox(new Label("Robots"), volume);
            page.setAccessibleRoleDescription("pane");
            page.setAccessibleText("Robots");
            var root = new StackPane(page);
            show(root);
            var tree = new AccessibleTree();
            var opened = ScreenReader.describePane(tree.build());
            volume.setValue(70);
            var changed = ScreenReader.describePane(tree.build());
            var sheet = new VBox(new Button("Reboot"));
            sheet.setAccessibleRoleDescription("pane");
            sheet.setAccessibleText("Bottom Sheet");
            root.getChildren().setAll(sheet);
            root.applyCss();
            root.layout();
            var sheetOpened = ScreenReader.describePane(tree.build());
            root.getChildren().setAll(new Button("Elsewhere"));
            root.applyCss();
            root.layout();
            var none = ScreenReader.describePane(tree.build());
            root.getChildren().setAll(page);
            root.applyCss();
            root.layout();
            return List.of(opened, changed, sheetOpened, none, ScreenReader.describePane(tree.build()));
        });
        assertEquals(List.of("pane\tRobots\n", "", "pane\tBottom Sheet\n", "", "pane\tRobots\n"), lines,
                "a new pane once, not a value that changed, nothing outside a pane");
    }

    private static Properties words(Path file) throws IOException {
        var words = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            words.load(reader);
        }
        return words;
    }

    private static void show(Region root) {
        if (stage == null) {
            stage = new Stage();
        }
        stage.setScene(new Scene(root, 360, 640));
        stage.show();
        root.applyCss();
        root.layout();
    }

    private static <T> T onFx(Supplier<T> work) {
        var result = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                result.complete(work.get());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        try {
            return result.get();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static Stage stage;

}
