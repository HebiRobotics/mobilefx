package us.hebi.mobile.ui.host;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.ui.host.AccessibleTree.Element;
import us.hebi.mobile.ui.host.AccessibleTree.Kind;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What a screen reader gets of a scene: one element per control in the scene graph's order with JavaFX's own
 * role, text and state, nothing of the skins, nothing hidden or scrolled out of a list, and what a double tap does
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class AccessibleTreeTest {

    @BeforeAll
    public static void startFx() throws Exception {
        System.setProperty("glass.platform", "Headless");
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        assertTrue(started.await(10, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    @AfterEach
    public void hide() {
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
        var results = onFx(() -> {
            var on = new ToggleButton();
            on.getStyleClass().add("switch");
            var list = new ListView<>(FXCollections.observableArrayList("First", "Second"));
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
            before.forEach(element -> AccessibleTree.adjust(element.node(), true));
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
        assertEquals(9, fields.length);
        assertEquals(String.valueOf(Kind.BUTTON.ordinal()), fields[1]);
        assertEquals("Tab here", fields[7]);
        assertEquals("Two lines", lines[1].split("\t", -1)[7]);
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
            return result.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static Stage stage;

}
