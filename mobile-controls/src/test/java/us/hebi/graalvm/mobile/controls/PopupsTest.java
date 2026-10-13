package us.hebi.graalvm.mobile.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.animation.Interpolator;
import javafx.application.Application;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PopupControl;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.robot.Robot;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.stage.PopupWindow;
import javafx.stage.Screen;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The stock popups as an installed theme shows them: a tap beside one or in the room for its shadow that only
 * closes it, a MenuButton's menu that takes the finger that opened it and lies over the button on iOS and opens at the lift on Android,
 * a ChoiceBox's menu and a ComboBox's list below the box, on iOS both over it as a UIMenu,
 * or above it and clear of the system bars and a landscape cutout, the box as wide as -mobile-width says, the list on its selected item, no CSS warnings inside the popups,
 * a DatePicker's CalendarView that a pick closes and that opens without the keyboard as an editable ComboBox's
 * list does, the finger's row lit in a list, the open motion only while the scene wants motion, a finger that scrolls a list or menu picks nothing,
 * and a menu taller than the screen that scrolls by a finger's drag and a held arrow, opens on the selected item and shows its rows under the arrows
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class PopupsTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterEach
    public void hidePopups() {
        FxPlatform.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    // below the box on Android, over it as UIMenu on iOS
    @Test
    public void choiceBoxMenuOpensAtTheBox() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var choice = choiceBox();
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
            FxPlatform.waitForEvents();
            assertInstanceOf(DropDownChoiceBoxSkin.class, FxPlatform.runAndWait(choice::getSkin), platform.name());
            FxPlatform.runAndWait(choice::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var box = choice.localToScreen(choice.getLayoutBounds());
                var menu = menuBounds(choice);
                if (platform == MobileOs.IOS) {
                    assertEquals(capsule(choice).getMinY(), menu.getMinY(), 1, platform.name() + " down from the capsule's top");
                } else {
                    assertEquals(box.getMaxY(), menu.getMinY(), 1, platform.name() + " below the box");
                }
                assertEquals(box.getMinX(), menu.getMinX(), 1, platform.name() + " at its left edge");
            });
            hidePopups();
        }
    }

    @Test
    public void choiceBoxOpensAboveWithoutRoomBelow() throws Exception {
        var choice = choiceBox();
        var spacer = FxPlatform.runAndWait(Region::new);
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxPlatform.runAndWait(() -> spacer.setMinHeight(500));
        var scene = FxPlatform.showScene(() -> new Scene(new VBox(spacer, choice)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var window = scene.getWindow();
            window.setY(Screen.getPrimary().getVisualBounds().getMaxY() - window.getHeight());
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(choice::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var box = choice.localToScreen(choice.getLayoutBounds());
            assertEquals(box.getMinY(), menuBounds(choice).getMaxY(), 1);
        });
        hidePopups();
    }

    @Test
    public void choiceBoxMenuStaysInTheSafeArea() throws Exception {
        var safeArea = new Insets(24, 0, 48, 0);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            MobileTheme.setPlatform(MobileOs.ANDROID);
        });
        try {
            // above the box with the more room, then below it
            for (double spacer : new double[]{500, 24}) {
                var choice = FxPlatform.runAndWait(() -> {
                    var created = new ChoiceBox<String>();
                    created.getItems().addAll(IntStream.range(0, 40).mapToObj(i -> "Item " + i).toList());
                    return created;
                });
                var space = FxPlatform.runAndWait(Region::new);
                FxPlatform.runAndWait(() -> space.setMinHeight(spacer));
                var scene = FxPlatform.showScene(() -> new Scene(new VBox(space, choice)), 393, 600);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(choice::show);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var box = choice.localToScreen(choice.getLayoutBounds());
                    var menu = menuBounds(choice);
                    double sceneY = scene.getWindow().getY() + scene.getY();
                    if (spacer > 300) {
                        assertEquals(sceneY + safeArea.getTop(), menu.getMinY(), 1, "below the status bar");
                        assertEquals(box.getMinY(), menu.getMaxY(), 1, "above the box");
                    } else {
                        assertEquals(box.getMaxY(), menu.getMinY(), 1, "below the box");
                        assertEquals(sceneY + scene.getHeight() - safeArea.getBottom(), menu.getMaxY(), 1, "above the navigation bar");
                    }
                });
                hidePopups();
            }
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    @Test
    public void choiceBoxKeepsItsWidthWhenItOpens() throws Exception {
        var choice = FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            var created = new ChoiceBox<String>();
            // the menu wider than the box
            created.getItems().addAll("Buttons", "Navigation", "A page with a much longer name");
            created.getSelectionModel().select(1);
            return created;
        });
        FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
        FxPlatform.waitForEvents();
        double closed = FxPlatform.runAndWait(choice::getWidth);
        FxPlatform.runAndWait(choice::show);
        FxPlatform.waitForEvents();
        double open = FxPlatform.runAndWait(choice::getWidth);
        assertTrue(FxPlatform.runAndWait(() -> menuBounds(choice).getWidth()) > closed, "a menu wider than the box");
        hidePopups();
        FxPlatform.waitForEvents();
        assertEquals(closed, open, 1E-6, "open");
        assertEquals(closed, FxPlatform.runAndWait(choice::getWidth), 1E-6, "closed again");
    }

    @Test
    public void comboBoxKeepsItsWidthWhenItOpens() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            // a row much wider than the box, and rows about as wide as it
            for (var items : List.of(List.of("Buttons", "Navigation", "A page with a much longer name"), List.of("Apple", "Banana", "Cherry"))) {
                var combo = FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    var created = new ComboBox<String>();
                    created.getItems().addAll(items);
                    created.getSelectionModel().select(1);
                    return created;
                });
                FxPlatform.showScene(() -> new Scene(new VBox(combo)), 393, 600);
                FxPlatform.waitForEvents();
                var what = platform + " " + items;
                double closed = FxPlatform.runAndWait(combo::getWidth);
                FxPlatform.runAndWait(combo::show);
                FxPlatform.waitForEvents();
                // the box is measured again at its next layout, as after a pick
                FxPlatform.runAndWait(combo::requestLayout);
                FxPlatform.waitForEvents();
                double open = FxPlatform.runAndWait(combo::getWidth);
                assertTrue(FxPlatform.runAndWait(() -> popupList(combo).getWidth()) >= closed, what + " a list as wide as the box or wider");
                hidePopups();
                FxPlatform.runAndWait(combo::requestLayout);
                FxPlatform.waitForEvents();
                assertEquals(closed, open, 1E-6, what + " open");
                assertEquals(closed, FxPlatform.runAndWait(combo::getWidth), 1E-6, what + " closed again");
            }
        }
    }

    @Test
    public void boxWidthFollowsThePlatform() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean combo : new boolean[]{true, false}) {
                var what = platform + (combo ? " ComboBox" : " ChoiceBox");
                double[] selected = boxWidths(platform, combo, false, "-mobile-width: selected");
                double[] longest = boxWidths(platform, combo, false, "-mobile-width: longest");
                // UIKit's pop-up button, as wide as the selected title
                assertTrue(selected[0] < selected[1] && selected[1] < selected[2], what + " selected " + List.of(selected[0], selected[1], selected[2]));
                assertEquals(selected[0], selected[3], 1E-6, what + " selected, open");
                assertEquals(selected[0], selected[4], 1E-6, what + " selected, closed again");
                // Android's Spinner, as wide as the longest item whatever is selected
                for (int i = 0; i < 5; i++) {
                    assertEquals(longest[0], longest[i], 1E-6, what + " longest " + i);
                }
                assertEquals(selected[2], longest[0], 1E-6, what + " longest");
                assertTrue(selected[5] >= selected[3] - 1, what + " selected, a popup of " + selected[5] + " under a box of " + selected[3]);
                assertTrue(longest[5] >= longest[3] - 1, what + " longest, a popup of " + longest[5] + " under a box of " + longest[3]);
                // the theme's own, which the app's style above overrides on either platform
                assertArrayEquals(platform == MobileOs.IOS ? selected : longest, boxWidths(platform, combo, false, null), 1E-6, what + " by its theme");
            }
            double[] editable = boxWidths(platform, true, true, null);
            for (int i = 0; i < 5; i++) {
                assertEquals(editable[0], editable[i], 1E-6, platform + " editable ComboBox " + i);
            }
        }
    }

    // The box's width with each of its three items selected, then with the first one again while open and closed
    // again, and its popup's
    private double[] boxWidths(MobileOs platform, boolean combo, boolean editable, String style) throws Exception {
        var items = List.of("Buttons", "Navigation", "A page with a longer name");
        Control box = FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            Control created;
            if (combo) {
                var comboBox = new ComboBox<String>();
                comboBox.getItems().addAll(items);
                comboBox.setEditable(editable);
                created = comboBox;
            } else {
                var choiceBox = new ChoiceBox<String>();
                choiceBox.getItems().addAll(items);
                created = choiceBox;
            }
            created.setStyle(style);
            return created;
        });
        FxPlatform.showScene(() -> new Scene(new VBox(box)), 393, 600);
        double[] widths = new double[6];
        for (int i = 0; i < 4; i++) {
            int index = i % 3;
            FxPlatform.runAndWait(() -> {
                if (box instanceof ComboBox<?> comboBox) {
                    comboBox.getSelectionModel().select(index);
                } else {
                    ((ChoiceBox<?>) box).getSelectionModel().select(index);
                }
            });
            FxPlatform.waitForEvents();
            if (i < 3) {
                widths[i] = FxPlatform.runAndWait(box::getWidth);
            }
        }
        FxPlatform.runAndWait(() -> {
            if (box instanceof ComboBox<?> comboBox) {
                comboBox.show();
            } else {
                ((ChoiceBox<?>) box).show();
            }
        });
        FxPlatform.waitForEvents();
        // the box is measured again at its next layout, as after a pick
        FxPlatform.runAndWait(box::requestLayout);
        FxPlatform.waitForEvents();
        widths[3] = FxPlatform.runAndWait(box::getWidth);
        widths[5] = FxPlatform.runAndWait(() -> box instanceof ChoiceBox<?> choiceBox
                ? menuBounds(choiceBox).getWidth()
                : ((ComboBoxListViewSkin<?>) box.getSkin()).getPopupContent().getLayoutBounds().getWidth());
        hidePopups();
        FxPlatform.runAndWait(box::requestLayout);
        FxPlatform.waitForEvents();
        widths[4] = FxPlatform.runAndWait(box::getWidth);
        return widths;
    }

    @Test
    public void choiceBoxArrowClearsALongLabel() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (double maxWidth : new double[]{Region.USE_COMPUTED_SIZE, 120}) {
                var choice = FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    var created = new ChoiceBox<String>();
                    created.getItems().addAll("Buttons", "Navigation drawer", "Medium title scrolled");
                    created.getSelectionModel().select(0);
                    created.setMaxWidth(maxWidth);
                    return created;
                });
                FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
                FxPlatform.waitForEvents();
                for (int index : new int[]{1, 2}) {
                    FxPlatform.runAndWait(() -> choice.getSelectionModel().select(index));
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        var what = platform + " " + choice.getValue() + " in " + choice.getWidth();
                        var text = choice.lookup(".label > .text");
                        var textEnd = choice.sceneToLocal(text.localToScene(text.getBoundsInLocal())).getMaxX();
                        // the arrow's shape is not scaled to its region, it is drawn at its own size around the middle
                        var arrow = (Region) choice.lookup(".open-button > .arrow");
                        double arrowStart = choice.sceneToLocal(arrow.localToScene(arrow.getLayoutBounds())).getCenterX()
                                - arrow.getShape().getLayoutBounds().getWidth() / 2;
                        assertTrue(arrowStart > textEnd, what + ": the arrow from " + arrowStart + ", the text to " + textEnd);
                        assertTrue(arrowStart < choice.getWidth(), what + " inside the box");
                    });
                }
            }
        }
    }

    @Test
    public void menuOpensWithoutTheLastTouchsHighlight() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            var choice = choiceBox();
            FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(choice::show);
            FxPlatform.waitForEvents();
            var robot = FxPlatform.runAndWait(Robot::new);
            FxPlatform.runAndWait(() -> {
                var row = menuItem(choice, 3);
                robot.mouseMove(row.localToScreen(row.getLayoutBounds().getCenterX(), row.getLayoutBounds().getCenterY()));
                robot.mousePress(MouseButton.PRIMARY);
            });
            FxPlatform.waitForEvents();
            var idle = FxPlatform.runAndWait(() -> fill(menuItem(choice, 0)));
            var selected = FxPlatform.runAndWait(() -> fill(menuItem(choice, 1)));
            var pressed = FxPlatform.runAndWait(() -> fill(menuItem(choice, 3)));
            assertEquals(Color.TRANSPARENT, idle, platform.name());
            assertNotEquals(idle, pressed, platform + " the finger's row");
            FxPlatform.runAndWait(() -> robot.mouseRelease(MouseButton.PRIMARY));
            FxPlatform.waitForEvents();
            assertEquals("Four", FxPlatform.runAndWait(choice::getValue), platform.name());

            // a touch leaves :pressed on the row it lifted from, and :hover on the row that opens under that point
            FxPlatform.runAndWait(choice::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var row = menuItem(choice, 2);
                robot.mouseMove(row.localToScreen(row.getLayoutBounds().getCenterX(), row.getLayoutBounds().getCenterY()));
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertTrue(menuItem(choice, 2).isHover(), platform + " hover");
                for (int i = 0; i < 3; i++) {
                    assertEquals(idle, fill(menuItem(choice, i)), platform + " row " + i + " reopened");
                }
                assertEquals(selected, fill(menuItem(choice, 3)), platform + " the selected row reopened");

                // and a finger that moves scrolls instead of picking
                var row = menuItem(choice, 2);
                var center = row.localToScene(row.getLayoutBounds().getCenterX(), row.getLayoutBounds().getCenterY());
                fire(row, MouseEvent.MOUSE_PRESSED, center, 0);
                assertEquals(pressed, fill(row), platform + " pressed");
                fire(row, MouseEvent.MOUSE_DRAGGED, center, -2 * Gestures.TOUCH_SLOP);
                assertEquals(idle, fill(row), platform + " dragged");
                fire(row, MouseEvent.MOUSE_RELEASED, center, -2 * Gestures.TOUCH_SLOP);
                robot.mouseMove(0, 0);
            });
            hidePopups();
        }
    }

    @Test
    public void splitMenuButtonArrowClearsAfterItsMenu() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var split = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                var created = new SplitMenuButton(new MenuItem("One"), new MenuItem("Two"));
                created.setText("Split");
                return created;
            });
            FxPlatform.showScene(() -> new Scene(new VBox(split)), 393, 600);
            FxPlatform.waitForEvents();
            var robot = FxPlatform.runAndWait(Robot::new);
            var arrow = FxPlatform.runAndWait(() -> (Region) split.lookup(".arrow-button"));
            for (String close : List.of("back", "pick")) {
                var what = platform + " after " + close;
                FxPlatform.runAndWait(() -> {
                    robot.mouseMove(arrow.localToScreen(arrow.getLayoutBounds().getCenterX(), arrow.getLayoutBounds().getCenterY()));
                    robot.mousePress(MouseButton.PRIMARY);
                    robot.mouseRelease(MouseButton.PRIMARY);
                });
                FxPlatform.waitForEvents();
                assertTrue(FxPlatform.runAndWait(split::isShowing), what + ": open");
                FxPlatform.runAndWait(() -> {
                    if (close.equals("back")) {
                        split.hide();
                    } else {
                        tapOn(menuItem(split, 1));
                    }
                });
                FxPlatform.waitForEvents();
                // a touch leaves :hover where it opened the menu, the headless platform's menu window took it
                FxPlatform.runAndWait(() -> robot.mouseMove(arrow.localToScreen(arrow.getLayoutBounds().getCenterX(), arrow.getLayoutBounds().getCenterY())));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertFalse(split.isShowing(), what);
                    assertTrue(split.isHover(), what + ": hover");
                    assertEquals(Color.TRANSPARENT, fill(arrow), what);
                    assertEquals(1, arrow.getOpacity(), 1E-6, what);
                });
            }
            FxPlatform.runAndWait(() -> robot.mouseMove(0, 0));
        }
    }

    // A SplitMenuButton's label is a button: it fires the action at the lift and opens no menu. The arrow opens the
    // menu, without a MobileRoot in the stock menu's window, and fires nothing.
    @Test
    public void splitMenuButtonLabelFiresItsAction() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var fired = new ArrayList<String>();
            var split = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                var created = (SplitMenuButton) dropDown("SplitMenuButton");
                created.setOnAction(event -> fired.add("action"));
                return created;
            });
            var scene = FxPlatform.showScene(() -> new Scene(new VBox(split)), 393, 600);
            FxPlatform.waitForEvents();
            var onLabel = FxPlatform.runAndWait(() -> sceneCenter(split.lookup(".label")));
            var onArrow = FxPlatform.runAndWait(() -> sceneCenter(split.lookup(".arrow-button")));
            FxPlatform.runAndWait(() -> {
                glass(scene, MouseEvent.MOUSE_MOVED, onLabel);
                glass(scene, MouseEvent.MOUSE_PRESSED, onLabel);
                assertTrue(split.isArmed(), platform + ": pressed while held");
                glass(scene, MouseEvent.MOUSE_RELEASED, onLabel);
                assertEquals(List.of("action"), fired, platform + ": fired at the lift, once");
                assertFalse(split.isArmed(), platform.name());
                assertFalse(split.isShowing(), platform + ": the label opens nothing");
                fired.clear();
            });
            touch(scene, platform == MobileOs.IOS, onArrow, onArrow);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertTrue(split.isShowing(), platform + ": the arrow opens the menu");
                assertNotNull(menuItem(split, 1), platform + ": in its window");
                assertEquals(List.of(), fired, platform + ": the arrow fires nothing");
            });
            hidePopups();
        }
    }

    @Test
    public void noCssWarningsInsidePopups() throws Exception {
        var warnings = new ArrayList<String>();
        var handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
                    warnings.add(record.getMessage());
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        var logger = Logger.getLogger("javafx.css");
        logger.addHandler(handler);
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var appearance : new MobileTheme.Appearance[]{MobileTheme.Appearance.LIGHT, MobileTheme.Appearance.DARK}) {
                    FxPlatform.runAndWait(() -> {
                        MobileTheme.setPlatform(platform);
                        MobileTheme.appearanceProperty().set(appearance);
                    });
                    var combo = FxPlatform.runAndWait(() -> new ComboBox<String>());
                    var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
                    var choice = choiceBox();
                    var menuButton = FxPlatform.runAndWait(() -> new MenuButton("Menu", null, new MenuItem("One")));
                    FxPlatform.runAndWait(() -> combo.getItems().addAll("One", "Two"));
                    FxPlatform.showScene(() -> new Scene(new VBox(combo, date, choice, menuButton)), 393, 600);
                    FxPlatform.waitForEvents();
                    for (Runnable show : new Runnable[]{combo::show, date::show, choice::show, menuButton::show}) {
                        FxPlatform.runAndWait(show);
                        FxPlatform.waitForEvents();
                        hidePopups();
                    }
                }
            }
        } finally {
            logger.removeHandler(handler);
        }
        assertEquals(List.of(), warnings);
    }

    @Test
    public void comboBoxListScrollsWithoutPicking() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = comboBox(platform);
            FxPlatform.runAndWait(combo::show);
            FxPlatform.waitForEvents();
            var list = FxPlatform.runAndWait(() -> popupList(combo));
            var cell = FxPlatform.runAndWait(() -> cell(list, 5));
            var center = FxPlatform.runAndWait(() -> dragUp(cell));
            // held still, so no fling outlives the test
            Thread.sleep(150);
            FxPlatform.runAndWait(() -> {
                fire(cell, MouseEvent.MOUSE_DRAGGED, center, -DRAG);
                fire(cell, MouseEvent.MOUSE_RELEASED, center, -DRAG);
                var moved = cell(list, 5);
                assertTrue(moved.localToScene(0, moved.getHeight() / 2).getY() < center.getY() - Gestures.TOUCH_SLOP, platform + " scrolled");
                assertTrue(combo.isShowing(), platform + " open after the drag");
                assertEquals("Item 2", combo.getValue(), platform.name());
            });
            hidePopups();
        }
    }

    @Test
    public void comboBoxRowLitUnderTheFingerOnly() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = comboBox(platform);
            FxPlatform.runAndWait(combo::show);
            FxPlatform.waitForEvents();
            // a touch leaves :hover on the row it lifted from
            var robot = FxPlatform.runAndWait(Robot::new);
            FxPlatform.runAndWait(() -> {
                var row = cell(popupList(combo), 6);
                robot.mouseMove(row.localToScreen(row.getLayoutBounds().getCenterX(), row.getLayoutBounds().getCenterY()));
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var list = popupList(combo);
                var idle = fill(cell(list, 4));
                assertEquals(Color.TRANSPARENT, idle, platform.name());
                var hovered = cell(list, 6);
                assertTrue(hovered.isHover(), platform + " hover");
                assertEquals(idle, fill(hovered), platform + " hovered");

                var row = cell(list, 5);
                var center = row.localToScene(row.getLayoutBounds().getCenterX(), row.getLayoutBounds().getCenterY());
                fire(row, MouseEvent.MOUSE_PRESSED, center, 0);
                assertNotEquals(idle, fill(row), platform + " pressed");
                fire(row, MouseEvent.MOUSE_DRAGGED, center, -2 * Gestures.TOUCH_SLOP);
                assertEquals(idle, fill(row), platform + " dragged");
                fire(row, MouseEvent.MOUSE_RELEASED, center, -2 * Gestures.TOUCH_SLOP);
                robot.mouseMove(0, 0);
            });
            hidePopups();
        }
    }

    @Test
    public void comboBoxTapPicksAndCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = comboBox(platform);
            // the second time on the row the first one selected
            for (int tap = 0; tap < 2; tap++) {
                FxPlatform.runAndWait(combo::show);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    tapOn(cell(popupList(combo), 5));
                    assertEquals("Item 5", combo.getValue(), platform.name());
                    assertFalse(combo.isShowing(), platform + " closed, also on the row that was selected");
                });
                FxPlatform.waitForEvents();
            }
        }
    }

    @Test
    public void comboBoxListStaysInTheSafeArea() throws Exception {
        var safeArea = new Insets(24, 0, 48, 0);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            MobileTheme.setPlatform(MobileOs.ANDROID);
        });
        try {
            // above the box with the more room, then below it, a list taller than either
            for (double spacer : new double[]{500, 24}) {
                var combo = FxPlatform.runAndWait(() -> {
                    var created = new ComboBox<String>();
                    created.getItems().addAll(IntStream.range(0, 40).mapToObj(i -> "Item " + i).toList());
                    created.setVisibleRowCount(20);
                    created.getSelectionModel().select(30);
                    return created;
                });
                var space = FxPlatform.runAndWait(Region::new);
                FxPlatform.runAndWait(() -> space.setMinHeight(spacer));
                var scene = FxPlatform.showScene(() -> new Scene(new VBox(space, combo)), 393, 600);
                FxPlatform.waitForEvents();
                // at the bottom of the screen, which has no room below it there, as a phone's
                FxPlatform.runAndWait(() -> {
                    var window = scene.getWindow();
                    window.setY(Screen.getPrimary().getVisualBounds().getMaxY() - window.getHeight());
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(combo::show);
                // as an HBox that fills its height asks in its next layout, where the stock skin reconfigures the list
                FxPlatform.runAndWait(() -> {
                    combo.requestLayout();
                    combo.maxHeight(-1);
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var box = combo.localToScreen(combo.getLayoutBounds());
                    var list = popupList(combo);
                    var shown = list.localToScreen(list.getLayoutBounds());
                    double sceneY = scene.getWindow().getY() + scene.getY();
                    if (spacer > 300) {
                        assertEquals(sceneY + safeArea.getTop(), shown.getMinY(), 1, "below the status bar");
                        assertEquals(box.getMinY(), shown.getMaxY(), 1, "above the box");
                    } else {
                        assertEquals(box.getMaxY(), shown.getMinY(), 1, "below the box");
                        assertEquals(sceneY + scene.getHeight() - safeArea.getBottom(), shown.getMaxY(), 1, "above the navigation bar");
                    }
                    assertVisible(list, 30);
                });
                hidePopups();
            }
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    @Test
    public void comboBoxListStaysInTheSafeAreaSizedLate() throws Exception {
        var safeArea = new Insets(24, 0, 48, 0);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            MobileTheme.setPlatform(MobileOs.ANDROID);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.ON);
        });
        try {
            // below the box, then above it
            for (double spacer : new double[]{200, 450}) {
                boolean down = spacer < 300;
                var combo = FxPlatform.runAndWait(() -> {
                    var created = new ComboBox<String>();
                    created.getItems().addAll(IntStream.range(0, 40).mapToObj(i -> "Item " + i).toList());
                    created.setVisibleRowCount(5);
                    created.getSelectionModel().select(30);
                    return created;
                });
                var space = FxPlatform.runAndWait(Region::new);
                FxPlatform.runAndWait(() -> space.setMinHeight(spacer));
                var scene = FxPlatform.showScene(() -> new Scene(new VBox(space, combo)), 393, 600);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var window = scene.getWindow();
                    window.setY(Screen.getPrimary().getVisualBounds().getMaxY() - window.getHeight());
                });
                FxPlatform.waitForEvents();
                // the list gets its full height only after the show, as on the phones, and the stock skin
                // reconfigures it at the box's next layout
                FxPlatform.runAndWait(() -> {
                    combo.show();
                    // at its place from the first frame, where the motion leaves it
                    var box = combo.localToScreen(combo.getLayoutBounds());
                    var list = popupList(combo);
                    var root = list.getScene().getRoot();
                    var motion = scale(root);
                    assertNotNull(motion, "opening with the motion");
                    root.getTransforms().remove(motion);
                    var shown = list.localToScreen(list.getLayoutBounds());
                    root.getTransforms().add(motion);
                    assertEquals(down ? box.getMaxY() : box.getMinY(), down ? shown.getMinY() : shown.getMaxY(), 1,
                            down ? "below the box at the show" : "above the box at the show");
                    combo.setVisibleRowCount(20);
                    combo.requestLayout();
                });
                var root = FxPlatform.runAndWait(() -> showingPopup().getScene().getRoot());
                FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> scale(root) == null));
                FxPlatform.runAndWait(combo::requestLayout);
                FxPlatform.waitForEvents();
                // then after the box moved, as a page scrolls, where the stock skin moves the list from inside the
                // window's own update, which leaves the window's anchor at the stock skin's spot
                for (String when : List.of("", " after the box moved")) {
                    if (!when.isEmpty()) {
                        FxPlatform.runAndWait(() -> space.setMinHeight(spacer - 10));
                        FxPlatform.waitForEvents();
                    }
                    FxPlatform.runAndWait(() -> {
                        var box = combo.localToScreen(combo.getLayoutBounds());
                        var list = popupList(combo);
                        var shown = list.localToScreen(list.getLayoutBounds());
                        double sceneY = scene.getWindow().getY() + scene.getY();
                        if (down) {
                            assertEquals(box.getMaxY(), shown.getMinY(), 1, "below the box" + when);
                            assertEquals(sceneY + scene.getHeight() - safeArea.getBottom(), shown.getMaxY(), 1, "above the navigation bar" + when);
                        } else {
                            assertEquals(sceneY + safeArea.getTop(), shown.getMinY(), 1, "below the status bar" + when);
                            assertEquals(box.getMinY(), shown.getMaxY(), 1, "above the box" + when);
                        }
                    });
                }
                hidePopups();
            }
        } finally {
            FxPlatform.runAndWait(() -> {
                MobileTheme.setSystemSafeArea(null);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
            });
        }
    }

    @Test
    public void comboBoxListOpensOnTheSelectedItem() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = comboBox(platform);
            FxPlatform.runAndWait(() -> combo.getSelectionModel().select(20));
            FxPlatform.runAndWait(combo::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> assertVisible(popupList(combo), 20));
            hidePopups();
        }
    }

    // the row of the index whole inside the list
    private static void assertVisible(ListView<?> list, int index) {
        var shown = list.localToScreen(list.getLayoutBounds());
        var row = list.lookupAll(".list-cell").stream()
                .filter(node -> node instanceof ListCell<?> cell && cell.getIndex() == index && cell.isVisible())
                .map(node -> node.localToScreen(node.getLayoutBounds()))
                .filter(bounds -> bounds != null && bounds.getMinY() >= shown.getMinY() - 1 && bounds.getMaxY() <= shown.getMaxY() + 1)
                .findFirst();
        assertTrue(row.isPresent(), "row " + index + " in the list");
    }

    @Test
    public void choiceBoxMenuDragPicksNothing() throws Exception {
        var choice = FxPlatform.runAndWait(() -> {
            var created = new ChoiceBox<String>();
            created.getItems().addAll(IntStream.range(0, 40).mapToObj(i -> "Item " + i).toList());
            created.getSelectionModel().select(2);
            return created;
        });
        FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(choice::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var item = menuItem(choice, 5);
            fire(item, MouseEvent.MOUSE_RELEASED, dragUp(item), -DRAG);
            assertTrue(choice.isShowing(), "open after the drag");
            assertEquals("Item 2", choice.getValue());

            tapOn(item);
            assertEquals("Item 5", choice.getValue());
            assertFalse(choice.isShowing(), "closed by the tap");
        });
    }

    @Test
    public void menuButtonMenuDragFiresNothing() throws Exception {
        var fired = new ArrayList<String>();
        var button = FxPlatform.runAndWait(() -> {
            var created = new MenuButton("Menu");
            for (int i = 0; i < 40; i++) {
                var item = new MenuItem("Item " + i);
                item.setOnAction(event -> fired.add(item.getText()));
                created.getItems().add(item);
            }
            return created;
        });
        FxPlatform.showScene(() -> new Scene(new VBox(button)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(button::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var item = menuItem(button, 5);
            fire(item, MouseEvent.MOUSE_RELEASED, dragUp(item), -DRAG);
            assertTrue(button.isShowing(), "open after the drag");
            assertEquals(List.of(), fired);

            tapOn(item);
            assertEquals(List.of("Item 5"), fired);
            assertFalse(button.isShowing(), "closed by the tap");
        });
    }

    // A tap beside an open menu or calendar closes it and goes no further, nor does a drag from there scroll the
    // page. In the iOS theme a list takes the tap too, in the Android theme it passes it on as the exposed dropdown
    // menu does.
    @Test
    public void outsideTapOnlyCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String kind : List.of("MenuButton", "SplitMenuButton", "DatePicker", "ChoiceBox", "ComboBox")) {
                boolean passesOn = platform == MobileOs.ANDROID && (kind.equals("ChoiceBox") || kind.equals("ComboBox"));
                var clicks = new ArrayList<String>();
                var toggle = FxPlatform.runAndWait(() -> new ToggleButton("Other"));
                var control = FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    toggle.setOnMouseClicked(event -> clicks.add("click"));
                    return dropDown(kind);
                });
                var page = FxPlatform.runAndWait(() -> {
                    var above = new Region();
                    above.setMinHeight(150);
                    var below = new Region();
                    below.setMinHeight(1200);
                    return new ScrollPane(new VBox(above, toggle, control, below));
                });
                var scene = FxPlatform.showScene(() -> new Scene(page), 393, 600);
                FxPlatform.waitForEvents();
                for (boolean drag : new boolean[]{false, true}) {
                    var what = platform + " " + kind + (drag ? " drag" : " tap");
                    FxPlatform.runAndWait(() -> show(control));
                    FxPlatform.waitForEvents();
                    assertTrue(FxPlatform.runAndWait(() -> isShowing(control)), what + ": open");
                    var onToggle = FxPlatform.runAndWait(() -> sceneCenter(toggle));
                    touch(scene, platform == MobileOs.IOS, onToggle, drag ? onToggle.add(0, -DRAG) : onToggle);
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        assertFalse(isShowing(control), what + ": closed");
                        assertEquals(passesOn && !drag, toggle.isSelected(), what + ": the button under the finger");
                        // the scene makes a click of a drag too
                        assertEquals(passesOn ? List.of("click") : List.of(), clicks, what + ": its click");
                        assertEquals(passesOn && drag, page.getVvalue() > 0, what + ": the page scrolled");
                        toggle.setSelected(false);
                        clicks.clear();
                        page.setVvalue(0);
                    });
                    FxPlatform.waitForEvents();
                    if (passesOn && drag) {
                        // the page's fling takes the next press
                        continue;
                    }
                    var again = FxPlatform.runAndWait(() -> sceneCenter(toggle));
                    touch(scene, platform == MobileOs.IOS, again, again);
                    FxPlatform.runAndWait(() -> {
                        assertTrue(toggle.isSelected(), what + ": the next tap acts");
                        toggle.setSelected(false);
                        clicks.clear();
                    });
                }
            }
        }
    }

    // The list and the calendar have no owner node, so a press on their own box hides them like one beside it
    @Test
    public void tapOnTheBoxOfAnOpenPopupCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String kind : List.of("MenuButton", "DatePicker", "ChoiceBox", "ComboBox")) {
                var control = FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    return dropDown(kind);
                });
                var scene = FxPlatform.showScene(() -> new Scene(new VBox(control)), 393, 600);
                FxPlatform.waitForEvents();
                var onBox = FxPlatform.runAndWait(() -> sceneCenter(kind.equals("DatePicker") ? control.lookup(".arrow-button") : control));
                // where an earlier touch left the pointer, the stock ComboBox goes by its enter (JDK-8118434)
                FxPlatform.runAndWait(() -> glass(scene, MouseEvent.MOUSE_MOVED, new Point2D(300, 500)));
                for (String step : List.of("opens", "closes", "opens again", "closes again")) {
                    touch(scene, platform == MobileOs.IOS, onBox, onBox);
                    FxPlatform.waitForEvents();
                    assertEquals(step.startsWith("opens"), FxPlatform.runAndWait(() -> isShowing(control)), platform + " " + kind + ": a tap on the box " + step);
                }
            }
        }
    }

    // UIMenu opens at the press and takes that finger: the page stays, the row it slides over is lit and the one it
    // lifts on chosen, and a lift beside the menu leaves it open
    @Test
    public void iosMenuTakesTheFingerThatOpenedIt() throws Exception {
        for (String kind : List.of("MenuButton", "SplitMenuButton")) {
            var fired = new ArrayList<String>();
            var button = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.IOS);
                var created = (MenuButton) dropDown(kind);
                created.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
                return created;
            });
            var page = FxPlatform.runAndWait(() -> page(button));
            var scene = FxPlatform.showScene(() -> new Scene(page), 393, 600);
            FxPlatform.waitForEvents();
            assertEquals(TouchMenuButtonSkin.class, FxPlatform.runAndWait(button::getSkin).getClass(), kind);
            var onButton = FxPlatform.runAndWait(() -> sceneCenter(kind.equals("MenuButton") ? button : button.lookup(".arrow-button")));

            FxPlatform.runAndWait(() -> {
                glass(scene, MouseEvent.MOUSE_ENTERED, onButton);
                glass(scene, MouseEvent.MOUSE_PRESSED, onButton);
                assertTrue(button.isShowing(), kind + ": open at the press");
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var row = menuItem(button, 1);
                var onRow = inScene(scene, row);
                slide(scene, onButton, onRow);
                assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE), kind + ": the row under the finger");
                assertFalse(menuItem(button, 0).getPseudoClassStates().contains(Gestures.ACTIVE), kind + ": the row it passed");
                glass(scene, MouseEvent.MOUSE_RELEASED, onRow);
                assertEquals(List.of("Two"), fired, kind + ": chosen at the lift");
                assertFalse(button.isShowing(), kind + ": closed by the choice");
                assertFalse(button.isArmed(), kind);
                fired.clear();
            });
            FxPlatform.waitForEvents();

            FxPlatform.runAndWait(() -> {
                var beside = onButton.add(0, -DRAG);
                glass(scene, MouseEvent.MOUSE_PRESSED, onButton);
                slide(scene, onButton, beside);
                glass(scene, MouseEvent.MOUSE_RELEASED, beside);
                assertEquals(0, page.getVvalue(), kind + ": the page under the menu");
                assertTrue(button.isShowing(), kind + ": open after a lift beside the menu");
                assertEquals(List.of(), fired, kind);
                assertFalse(button.isArmed(), kind);
                button.hide();
            });
            FxPlatform.waitForEvents();

            FxPlatform.runAndWait(() -> {
                glass(scene, MouseEvent.MOUSE_PRESSED, onButton);
                glass(scene, MouseEvent.MOUSE_RELEASED, onButton);
                assertTrue(button.isShowing(), kind + ": open after a tap");
                assertEquals(List.of(), fired, kind);
            });
            hidePopups();
        }
    }

    // UIMenu is 250 pt wide whatever its button's width, lies over the button from its far edge toward the middle of
    // the screen, inside the safe area however long it is, and marks the selected row with the checkmark in the
    // column in front of the rows. Android's list drops from the box as wide as it and fills the selected row.
    @Test
    public void iosComboBoxListIsAMenuOverTheBox() throws Exception {
        var safeArea = new Insets(59, 0, 34, 0);
        FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea)));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                // in the upper half, in the lower half, and a list taller than the screen
                for (double spacer : new double[]{100, 500, 400.5}) {
                    boolean tall = spacer == 400.5;
                    var combo = FxPlatform.runAndWait(() -> {
                        MobileTheme.setPlatform(platform);
                        var created = new ComboBox<String>();
                        created.getItems().addAll(IntStream.range(0, tall ? 30 : 3).mapToObj(i -> "Item " + i).toList());
                        created.setVisibleRowCount(30);
                        created.getSelectionModel().select(1);
                        return created;
                    });
                    var space = FxPlatform.runAndWait(Region::new);
                    FxPlatform.runAndWait(() -> space.setMinHeight(spacer));
                    var scene = FxPlatform.showScene(() -> new Scene(new VBox(space, combo)), 393, 852);
                    // an iPhone's height, whole on the headless screen
                    FxPlatform.runAndWait(() -> scene.getWindow().setY(Screen.getPrimary().getVisualBounds().getMinY()));
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(combo::show);
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        var what = platform + " at " + spacer;
                        var box = combo.localToScreen(combo.getLayoutBounds());
                        var list = popupList(combo);
                        var shown = list.localToScreen(list.getLayoutBounds());
                        double sceneY = scene.getWindow().getY() + scene.getY();
                        var selected = cell(list, 1);
                        var check = selected.lookup(".left-container > .check");
                        if (platform == MobileOs.ANDROID) {
                            assertNull(check, what);
                            assertTrue(tall || shown.getMinY() >= box.getMaxY() - 1, what + ": below the box");
                            return;
                        }
                        assertEquals(250, shown.getWidth(), 1, what + ": UIMenu's width over a box of " + box.getWidth());
                        assertTrue(shown.getMinY() >= sceneY + safeArea.getTop() - 1 && shown.getMaxY() <= sceneY + scene.getHeight() - safeArea.getBottom() + 1,
                                what + ": inside the safe area " + shown);
                        if (tall) {
                            assertEquals(sceneY + scene.getHeight() - safeArea.getBottom() - (sceneY + safeArea.getTop()), shown.getHeight(), 1, what + ": as tall as the safe area");
                        } else if (spacer < 300) {
                            assertEquals(capsule(combo).getMinY(), shown.getMinY(), 1, what + ": down from the capsule's top");
                        } else {
                            assertEquals(capsule(combo).getMaxY(), shown.getMaxY(), 1, what + ": up from the capsule's bottom");
                        }
                        assertNotEquals(Color.TRANSPARENT, fill(check), what + ": the selected row's checkmark");
                        var other = cell(list, 2);
                        assertEquals(Color.TRANSPARENT, fill(other.lookup(".left-container > .check")), what + ": no mark on another row");
                        var column = (Region) selected.lookup(".left-container");
                        var text = selected.lookup(".text");
                        assertTrue(column.getWidth() > check.getLayoutBounds().getWidth(), what + ": a gap behind the mark");
                        assertEquals(selected.localToScene(column.getBoundsInParent()).getMaxX(), text.localToScene(text.getLayoutBounds()).getMinX(), 1,
                                what + ": the text behind the column");
                    });
                    hidePopups();
                }
            }
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    // UIKit's pop-up button is one control for both: a ChoiceBox's menu lies over the box as a ComboBox's list, down
    // from the box's top in the upper half and up from its bottom in the lower one, and a long one fills the safe
    // area with the selected row in it. Android's drops below the box as before.
    @Test
    public void iosChoiceBoxMenuLiesOverTheBox() throws Exception {
        var safeArea = new Insets(59, 0, 34, 0);
        FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea)));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                // in the upper half, in the lower half, and a menu taller than the screen
                for (double spacer : new double[]{100, 500, 400.5}) {
                    boolean tall = spacer == 400.5;
                    var choice = FxPlatform.runAndWait(() -> {
                        MobileTheme.setPlatform(platform);
                        var created = new ChoiceBox<String>();
                        created.getItems().addAll(IntStream.range(0, tall ? 40 : 3).mapToObj(i -> "Item " + i).toList());
                        created.getSelectionModel().select(tall ? 30 : 1);
                        return created;
                    });
                    var space = FxPlatform.runAndWait(Region::new);
                    FxPlatform.runAndWait(() -> space.setMinHeight(spacer));
                    var scene = FxPlatform.showScene(() -> new Scene(new VBox(space, choice)), 393, 852);
                    // an iPhone's height, whole on the headless screen
                    FxPlatform.runAndWait(() -> scene.getWindow().setY(Screen.getPrimary().getVisualBounds().getMinY()));
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(choice::show);
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        var what = platform + " at " + spacer;
                        var box = choice.localToScreen(choice.getLayoutBounds());
                        var menu = menuBounds(choice);
                        double top = scene.getWindow().getY() + scene.getY() + safeArea.getTop();
                        double bottom = scene.getWindow().getY() + scene.getY() + scene.getHeight() - safeArea.getBottom();
                        assertTrue(menu.getMinY() >= top - 1 && menu.getMaxY() <= bottom + 1, what + ": inside the safe area " + menu);
                        if (platform == MobileOs.ANDROID) {
                            assertTrue(menu.getMinY() >= box.getMaxY() - 1 || menu.getMaxY() <= box.getMinY() + 1, what + ": below or above the box");
                            return;
                        }
                        if (tall) {
                            assertEquals(bottom - top, menu.getHeight(), 1, what + ": as tall as the safe area");
                            var selected = menuItem(choice, 30);
                            var row = selected.localToScreen(selected.getLayoutBounds());
                            assertTrue(row.getMinY() >= menu.getMinY() && row.getMaxY() <= menu.getMaxY(), what + ": the selected row in the menu");
                        } else if (spacer < 300) {
                            assertEquals(capsule(choice).getMinY(), menu.getMinY(), 1, what + ": down from the capsule's top");
                        } else {
                            assertEquals(capsule(choice).getMaxY(), menu.getMaxY(), 1, what + ": up from the capsule's bottom");
                        }
                    });
                    hidePopups();
                }
            }
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    // The stock skin puts an open list back below the box when the box is next measured after a show, and when the
    // box changes its size. Nothing reads the popup's place in between, as on a phone once the open motion is over.
    @Test
    public void iosComboBoxListStaysOverTheBoxAfterTheShow() throws Exception {
        var safeArea = new Insets(59, 0, 34, 0);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            MobileTheme.setPlatform(MobileOs.IOS);
        });
        try {
            // in the upper half, in the lower half
            for (double spacer : new double[]{100, 500}) {
                var combo = FxPlatform.runAndWait(() -> {
                    var created = new ComboBox<String>();
                    created.getItems().addAll("Apple", "Banana", "Cherry");
                    created.getSelectionModel().select(0);
                    return created;
                });
                var space = FxPlatform.runAndWait(Region::new);
                FxPlatform.runAndWait(() -> space.setMinHeight(spacer));
                var page = FxPlatform.runAndWait(() -> new VBox(space, combo));
                FxPlatform.runAndWait(() -> page.setPadding(new Insets(0, 16, 0, 16)));
                var scene = FxPlatform.showScene(() -> new Scene(page), 393, 852);
                FxPlatform.runAndWait(() -> scene.getWindow().setY(Screen.getPrimary().getVisualBounds().getMinY()));
                FxPlatform.waitForEvents();
                // each on the first show of a list and on a later one
                for (String then : List.of("measured after the first show", "wider after the second show", "measured after the third show")) {
                    FxPlatform.runAndWait(() -> {
                        combo.show();
                        if (then.startsWith("wider")) {
                            combo.setMinWidth(combo.getWidth() + 20);
                        } else {
                            combo.requestLayout();
                        }
                    });
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        var what = "at " + spacer + " " + then;
                        var box = combo.localToScreen(combo.getLayoutBounds());
                        var list = popupList(combo);
                        var shown = list.localToScreen(list.getLayoutBounds());
                        if (spacer < 300) {
                            assertEquals(capsule(combo).getMinY(), shown.getMinY(), 1, what + ": down from the capsule's top");
                        } else {
                            assertEquals(capsule(combo).getMaxY(), shown.getMaxY(), 1, what + ": up from the capsule's bottom");
                        }
                        assertEquals(box.getMinX(), shown.getMinX(), 1, what + ": at the box's left edge");
                        combo.hide();
                    });
                    FxPlatform.waitForEvents();
                }
            }
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    // A tap on a ComboBox takes the focus from a text field, whose keyboard then goes and with it the page's lift.
    // The box moves down under the list that was placed against the lifted page.
    @Test
    public void comboBoxListFollowsItsBoxWhenTheKeyboardGoes() throws Exception {
        var safeArea = new Insets(24, 0, 48, 0);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            MobileTheme.setPlatform(MobileOs.ANDROID);
        });
        try {
            var combo = FxPlatform.runAndWait(() -> {
                var created = new ComboBox<String>();
                created.getItems().addAll(IntStream.range(0, 40).mapToObj(i -> "Item " + i).toList());
                created.setVisibleRowCount(20);
                return created;
            });
            var page = FxPlatform.runAndWait(() -> {
                var above = new Region();
                above.setMinHeight(900);
                return new ScrollPane(new VBox(above, combo));
            });
            var scene = FxPlatform.showScene(() -> new Scene(page), 393, 600);
            FxPlatform.waitForEvents();
            var lift = FxPlatform.runAndWait(() -> new KeyboardLift(page));
            FxPlatform.runAndWait(() -> lift.setKeyboard(250, Duration.ZERO, Interpolator.LINEAR));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> page.setVvalue(1));
            FxPlatform.waitForEvents();
            double lifted = FxPlatform.runAndWait(() -> combo.localToScreen(combo.getLayoutBounds()).getMinY());
            FxPlatform.runAndWait(combo::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> lift.setKeyboard(0, Duration.ZERO, Interpolator.LINEAR));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var box = combo.localToScreen(combo.getLayoutBounds());
                var list = popupList(combo);
                var shown = list.localToScreen(list.getLayoutBounds());
                double sceneY = scene.getWindow().getY() + scene.getY();
                assertTrue(box.getMinY() > lifted + 100, "the box came down with the page, from " + lifted + " to " + box.getMinY());
                assertEquals(box.getMinY(), shown.getMaxY(), 1, "above the box where it is now");
                assertEquals(sceneY + safeArea.getTop(), shown.getMinY(), 1, "below the status bar");
            });
        } finally {
            hidePopups();
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    // On the iPhone the list measured its rows in the box's style first and was 7 pt wider after the show, which
    // took its right edge from 385 to 392.3 pt
    @Test
    public void comboBoxListKeepsItsMarginWhenItGrowsWider() throws Exception {
        var safeArea = new Insets(59, 0, 34, 0);
        FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea)));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                // [px] of the list's rows
                var rowWidth = new SimpleDoubleProperty(100);
                var combo = FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    var created = new ComboBox<String>();
                    created.getItems().addAll("Apple", "Banana", "Cherry");
                    created.getSelectionModel().select(0);
                    created.setCellFactory(view -> {
                        var cell = new ListCell<String>() {
                            @Override
                            protected void updateItem(String item, boolean empty) {
                                super.updateItem(item, empty);
                                setText(empty ? null : item);
                            }
                        };
                        cell.prefWidthProperty().bind(rowWidth);
                        return cell;
                    });
                    return created;
                });
                var page = FxPlatform.runAndWait(() -> new VBox(combo));
                FxPlatform.runAndWait(() -> {
                    page.setAlignment(Pos.TOP_RIGHT);
                    page.setPadding(new Insets(100, 16, 0, 16));
                });
                FxPlatform.showScene(() -> new Scene(page), 393, 852);
                FxPlatform.waitForEvents();
                // the stock skin sizes the list when the box is next measured after a show
                double placed = FxPlatform.runAndWait(() -> {
                    combo.show();
                    rowWidth.set(250);
                    combo.requestLayout();
                    return popupList(combo).getWidth();
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var box = combo.localToScreen(combo.getLayoutBounds());
                    var list = popupList(combo);
                    var shown = list.localToScreen(list.getLayoutBounds());
                    assertTrue(shown.getWidth() > placed + 20, platform + ": wider than the " + placed + " px it was placed with " + shown);
                    assertEquals(DropDownChoiceBoxSkin.area(combo, box).getMaxX() - TextMenu.MARGIN, shown.getMaxX(), 1,
                            platform + ": the margin to the right edge " + shown);
                    // and by itself, with the window where it is
                    list.resize(list.getWidth() + 10, list.getHeight());
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var box = combo.localToScreen(combo.getLayoutBounds());
                    var shown = popupList(combo).localToScreen(popupList(combo).getLayoutBounds());
                    assertEquals(DropDownChoiceBoxSkin.area(combo, box).getMaxX() - TextMenu.MARGIN, shown.getMaxX(), 1,
                            platform + ": the margin to the right edge after a late size " + shown);
                });
                hidePopups();
            }
        } finally {
            hidePopups();
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    // the stock fix puts the side of a menu that is wider than the room on the screen's edge, at the show and again
    // when the menu grows while it shows. The open motion scales the menu about its button meanwhile.
    @Test
    public void menuButtonMenuKeepsAMarginFromTheScreenEdges() throws Exception {
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var animations : List.of(MobileTheme.Animations.OFF, MobileTheme.Animations.ON)) {
                    var button = FxPlatform.runAndWait(() -> {
                        MobileTheme.setPlatform(platform);
                        return new MenuButton("Menu", null, new MenuItem("An item with a long name"), new MenuItem("Two"));
                    });
                    var column = FxPlatform.runAndWait(() -> new VBox(button));
                    FxPlatform.runAndWait(() -> column.setAlignment(Pos.TOP_RIGHT));
                    var scene = FxPlatform.showScene(() -> new Scene(column), 393, 600);
                    var window = scene.getWindow();
                    var screen = Screen.getPrimary().getVisualBounds();
                    double windowX = FxPlatform.runAndWait(window::getX);
                    var what = platform + " animations " + animations;
                    try {
                        FxPlatform.runAndWait(() -> {
                            MobileTheme.animationsProperty().set(animations);
                            window.setX(screen.getMaxX() - window.getWidth());
                        });
                        FxPlatform.waitForEvents();
                        FxPlatform.runAndWait(button::show);
                        var root = FxPlatform.runAndWait(() -> showingPopup().getScene().getRoot());
                        var widths = new ArrayList<Double>();
                        for (String when : List.of("", " with a longer item")) {
                            if (!when.isEmpty()) {
                                FxPlatform.runAndWait(() -> button.getItems().add(new MenuItem("An item with a name that is much longer than the others")));
                            }
                            FxPlatform.waitForEvents();
                            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> scale(root) == null));
                            FxPlatform.runAndWait(() -> {
                                var content = ((PopupControl) showingPopup()).getSkin().getNode();
                                var shown = content.localToScreen(content.getLayoutBounds());
                                widths.add(shown.getWidth());
                                assertEquals(screen.getMaxX(), button.localToScreen(button.getLayoutBounds()).getMaxX(), 1, what + ": a button at the right edge");
                                assertEquals(screen.getMaxX() - TextMenu.MARGIN, shown.getMaxX(), 1, what + ": the margin from the right edge" + when);
                            });
                        }
                        assertTrue(widths.get(1) > widths.get(0) + TextMenu.MARGIN, what + ": a menu that grew, " + widths);
                    } finally {
                        hidePopups();
                        FxPlatform.runAndWait(() -> window.setX(windowX));
                    }
                }
            }
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
        }
    }

    // UIKit's pull-down button: the menu lies over the button like a ChoiceBox's, down from the button's top in the
    // upper half and up from its bottom in the lower one, inside the safe area, also once the open motion is over,
    // the button was measured again and the menu grew. A tap where the button was is then one on a row. Android's
    // drops below the button as before, and so does a SplitMenuButton's.
    @Test
    public void iosMenuButtonMenuLiesOverTheButton() throws Exception {
        var safeArea = new Insets(59, 0, 34, 0);
        FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea)));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var animations : List.of(MobileTheme.Animations.OFF, MobileTheme.Animations.ON)) {
                    for (String kind : List.of("MenuButton", "SplitMenuButton")) {
                        // in the upper half, in the lower half, and in the upper half without the room for its menu
                        for (double spacer : new double[]{100, 500, 300}) {
                            boolean over = platform == MobileOs.IOS && kind.equals("MenuButton");
                            boolean many = spacer == 300;
                            if (many && !over) {
                                continue;
                            }
                            var fired = new ArrayList<String>();
                            var button = FxPlatform.runAndWait(() -> {
                                MobileTheme.setPlatform(platform);
                                MobileTheme.animationsProperty().set(animations);
                                var created = (MenuButton) dropDown(kind);
                                if (many) {
                                    created.getItems().addAll(IntStream.range(0, 12).mapToObj(i -> new MenuItem("Item " + i)).toList());
                                }
                                created.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
                                return created;
                            });
                            var space = FxPlatform.runAndWait(Region::new);
                            FxPlatform.runAndWait(() -> space.setMinHeight(spacer));
                            var page = FxPlatform.runAndWait(() -> new VBox(space, button));
                            FxPlatform.runAndWait(() -> page.setPadding(new Insets(0, 16, 0, 16)));
                            var scene = FxPlatform.showScene(() -> new Scene(page), 393, 852);
                            // an iPhone's height, whole on the headless screen
                            FxPlatform.runAndWait(() -> scene.getWindow().setY(Screen.getPrimary().getVisualBounds().getMinY()));
                            FxPlatform.waitForEvents();
                            FxPlatform.runAndWait(button::show);
                            var menu = FxPlatform.runAndWait(() -> (PopupControl) showingPopup());
                            var root = FxPlatform.runAndWait(() -> menu.getScene().getRoot());
                            for (String when : List.of("at the show", "measured again", "with another item")) {
                                FxPlatform.runAndWait(() -> {
                                    if (when.startsWith("measured")) {
                                        button.requestLayout();
                                    } else if (when.startsWith("with")) {
                                        button.getItems().add(new MenuItem("Another"));
                                    }
                                });
                                FxPlatform.waitForEvents();
                                // at rest, where nothing reads the popup's place any more
                                FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> scale(root) == null));
                                FxPlatform.runAndWait(() -> {
                                    var what = platform + " " + kind + " animations " + animations + " at " + spacer + " " + when;
                                    var box = button.localToScreen(button.getLayoutBounds());
                                    var content = menu.getSkin().getNode();
                                    var shown = content.localToScreen(content.getLayoutBounds());
                                    double top = scene.getWindow().getY() + scene.getY() + safeArea.getTop();
                                    double bottom = scene.getWindow().getY() + scene.getY() + scene.getHeight() - safeArea.getBottom();
                                    if (!over) {
                                        assertEquals(box.getMaxY(), shown.getMinY(), 1, what + ": below the button");
                                        return;
                                    }
                                    assertTrue(shown.getMinY() >= top - 1 && shown.getMaxY() <= bottom + 1, what + ": inside the safe area " + shown);
                                    assertEquals(box.getMinX(), shown.getMinX(), 1, what + ": at the button's left edge");
                                    if (many) {
                                        assertTrue(shown.getMinY() < box.getMinY() - 1, what + ": more rows than fit below the button's top");
                                        assertEquals(bottom, shown.getMaxY(), 1, what + ": up to the safe area's bottom");
                                    } else if (spacer < 300) {
                                        assertEquals(capsule(button).getMinY(), shown.getMinY(), 1, what + ": down from the capsule's top");
                                    } else {
                                        assertEquals(capsule(button).getMaxY(), shown.getMaxY(), 1, what + ": up from the capsule's bottom");
                                    }
                                });
                            }
                            if (over && spacer == 100) {
                                FxPlatform.runAndWait(() -> {
                                    var what = "animations " + animations + ": a tap where the button was";
                                    var popupScene = menu.getScene();
                                    var onButton = button.localToScreen(button.getLayoutBounds().getCenterX(), button.getLayoutBounds().getCenterY());
                                    var inMenu = new Point2D(onButton.getX() - menu.getX() - popupScene.getX(), onButton.getY() - menu.getY() - popupScene.getY());
                                    glass(popupScene, MouseEvent.MOUSE_ENTERED, inMenu);
                                    glass(popupScene, MouseEvent.MOUSE_PRESSED, inMenu);
                                    glass(popupScene, MouseEvent.MOUSE_RELEASED, inMenu);
                                    assertEquals(List.of("One"), fired, what + " picks the row under it");
                                    assertFalse(button.isShowing(), what + " closes the menu");
                                });
                            }
                            hidePopups();
                        }
                    }
                }
            }
        } finally {
            FxPlatform.runAndWait(() -> {
                MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
                MobileTheme.setSystemSafeArea(null);
            });
        }
    }

    // The capsule is what the theme draws of the control, the fill inside its bounds. One that an app styles to fill
    // its bounds has the menu or list at its bounds.
    @Test
    public void iosMenuLiesOverWhatTheThemeDraws() throws Exception {
        for (String kind : List.of("MenuButton", "ChoiceBox", "ComboBox")) {
            // in the upper half, in the lower half
            for (double spacer : new double[]{100, 500}) {
                var control = FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(MobileOs.IOS);
                    var created = dropDown(kind);
                    created.setStyle("-fx-background-insets: 0;");
                    return created;
                });
                var space = FxPlatform.runAndWait(Region::new);
                FxPlatform.runAndWait(() -> space.setMinHeight(spacer));
                var scene = FxPlatform.showScene(() -> new Scene(new VBox(space, control)), 393, 852);
                // an iPhone's height, whole on the headless screen
                FxPlatform.runAndWait(() -> scene.getWindow().setY(Screen.getPrimary().getVisualBounds().getMinY()));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var what = kind + " at " + spacer;
                    var box = control.localToScreen(control.getLayoutBounds());
                    var content = ((PopupControl) showingPopup()).getSkin().getNode();
                    var shown = content.localToScreen(content.getLayoutBounds());
                    if (spacer < 300) {
                        assertEquals(box.getMinY(), shown.getMinY(), 1, what + ": down from the top of its bounds");
                    } else {
                        assertEquals(box.getMaxY(), shown.getMaxY(), 1, what + ": up from the bottom of its bounds");
                    }
                });
                hidePopups();
            }
        }
    }

    // UIMenu of iOS 27 has 42 pt rows with no line between them and 10 pt above the first and below the last,
    // Material's menu 48 dp rows in 8 dp, in the menus and in a ComboBox's list alike
    @Test
    public void menuRowsAndPaddingFollowThePlatform() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            double rowHeight = platform == MobileOs.IOS ? 42 : 48;
            double padding = platform == MobileOs.IOS ? 10 : 8;
            for (String kind : List.of("ChoiceBox", "ComboBox", "MenuButton")) {
                var control = FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    return dropDown(kind);
                });
                FxPlatform.showScene(() -> new Scene(new VBox(control)), 393, 600);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var what = platform + " " + kind;
                    var card = ((PopupControl) showingPopup()).getSkin().getNode();
                    var rows = card.lookupAll(kind.equals("ComboBox") ? ".list-cell:filled" : ".menu-item").stream()
                            .map(node -> (Region) node)
                            .sorted(Comparator.comparingDouble(row -> row.localToScreen(0, 0).getY()))
                            .toList();
                    assertEquals(2, rows.size(), what);
                    var shown = card.localToScreen(card.getLayoutBounds());
                    for (var row : rows) {
                        assertEquals(rowHeight, row.getHeight(), 0.5, what + ": a row's height");
                        // AtlantaFX's list cells keep a clear px below them
                        assertTrue(row.getBorder() == null || row.getBorder().getStrokes().stream().noneMatch(stroke ->
                                stroke.getWidths().getTop() > 0 && !Color.TRANSPARENT.equals(stroke.getTopStroke())
                                        || stroke.getWidths().getBottom() > 0 && !Color.TRANSPARENT.equals(stroke.getBottomStroke())), what + ": no line between the rows");
                        assertTrue(row.getBorder() == null || row.getBorder().getInsets().getLeft() == 0, what + ": no room beside a line");
                    }
                    assertEquals(padding, rows.get(0).localToScreen(0, 0).getY() - shown.getMinY(), 0.5, what + ": above the first row");
                    // a ListView asks for one px more than its rows (VirtualContainerBase.getVirtualFlowPreferredHeight)
                    double extra = kind.equals("ComboBox") ? 1 : 0;
                    assertEquals(padding + extra, shown.getMaxY() - rows.get(1).localToScreen(0, rows.get(1).getHeight()).getY(), 0.5, what + ": below the last row");
                });
                hidePopups();
            }
        }
    }

    // A View's click: the button is pressed while held and opens its menu when the finger lifts on it, not where it
    // slid off it or scrolled the page
    @Test
    public void androidMenuOpensAtTheLift() throws Exception {
        for (String kind : List.of("MenuButton", "SplitMenuButton")) {
            var button = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                return (MenuButton) dropDown(kind);
            });
            var page = FxPlatform.runAndWait(() -> page(button));
            var scene = FxPlatform.showScene(() -> new Scene(page), 393, 600);
            FxPlatform.waitForEvents();
            var onButton = FxPlatform.runAndWait(() -> sceneCenter(kind.equals("MenuButton") ? button : button.lookup(".arrow-button")));
            FxPlatform.runAndWait(() -> {
                glass(scene, MouseEvent.MOUSE_MOVED, onButton);
                glass(scene, MouseEvent.MOUSE_PRESSED, onButton);
                assertFalse(button.isShowing(), kind + ": closed while held");
                assertTrue(button.isArmed(), kind + ": pressed while held");
                glass(scene, MouseEvent.MOUSE_RELEASED, onButton);
                assertTrue(button.isShowing(), kind + ": open at the lift");
                assertFalse(button.isArmed(), kind);
                button.hide();

                var beside = onButton.add(200, 0);
                glass(scene, MouseEvent.MOUSE_PRESSED, onButton);
                slide(scene, onButton, beside);
                assertFalse(button.isArmed(), kind + ": let go beside the button");
                slide(scene, beside, onButton);
                glass(scene, MouseEvent.MOUSE_RELEASED, onButton);
                assertFalse(button.isShowing(), kind + ": closed after sliding off the button");

                glass(scene, MouseEvent.MOUSE_PRESSED, onButton);
                slide(scene, onButton, onButton.add(0, -DRAG));
            });
            // held still, so no fling outlives the test
            Thread.sleep(150);
            FxPlatform.runAndWait(() -> {
                glass(scene, MouseEvent.MOUSE_DRAGGED, onButton.add(0, -DRAG));
                glass(scene, MouseEvent.MOUSE_RELEASED, onButton.add(0, -DRAG));
                assertTrue(page.getVvalue() > 0, kind + ": the page scrolled");
                assertFalse(button.isShowing(), kind + ": closed after a scroll");
                assertFalse(button.isArmed(), kind);
            });
        }
    }

    // a page that scrolls with the control a finger's drag from its top
    private static ScrollPane page(Control control) {
        var above = new Region();
        above.setMinHeight(150);
        var below = new Region();
        below.setMinHeight(1200);
        return new ScrollPane(new VBox(above, control, below));
    }

    // the middle of a node of a popup in the coordinates of the scene under it, where a finger from there stays
    private static Point2D inScene(Scene scene, Node node) {
        var screen = node.localToScreen(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
        return new Point2D(screen.getX() - scene.getWindow().getX() - scene.getX(), screen.getY() - scene.getWindow().getY() - scene.getY());
    }

    // a finger that is down, in steps of 10 px
    private static void slide(Scene scene, Point2D from, Point2D to) {
        int steps = (int) Math.ceil(from.distance(to) / 10);
        for (int i = 1; i <= steps; i++) {
            glass(scene, MouseEvent.MOUSE_DRAGGED, from.add(to.subtract(from).multiply(i / (double) steps)));
        }
    }

    // the stock behavior opens a closed menu at any release on the box
    @Test
    public void choiceBoxClosedUnderTheFingerStaysClosed() throws Exception {
        var choice = choiceBox();
        FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(choice::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var center = sceneCenter(choice);
            fire(choice, MouseEvent.MOUSE_PRESSED, center, 0);
            choice.hide();
            fire(choice, MouseEvent.MOUSE_RELEASED, center, 0);
            assertFalse(choice.isShowing(), "closed between the press and the lift");
            tapOn(choice);
            assertTrue(choice.isShowing(), "the next tap opens it");
        });
    }

    // The popup's window is larger than its menu, list or calendar by the room for the shadow, which lies over the box
    // above it. A tap there closes the popup, and the box under it does not open it again with the release.
    @Test
    public void tapInAPopupsShadowCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String kind : List.of("ChoiceBox", "MenuButton", "ComboBox", "DatePicker")) {
                var control = FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    return dropDown(kind);
                });
                FxPlatform.showScene(() -> new Scene(new VBox(control)), 393, 600);
                FxPlatform.waitForEvents();
                var robot = FxPlatform.runAndWait(Robot::new);
                for (String side : List.of("above", "below")) {
                    var what = platform + " " + kind + " " + side;
                    FxPlatform.runAndWait(() -> show(control));
                    FxPlatform.waitForEvents();
                    var menu = FxPlatform.runAndWait(() -> (PopupControl) showingPopup());
                    var point = FxPlatform.runAndWait(() -> {
                        var content = menu.getSkin().getNode();
                        var shown = content.localToScreen(content.getLayoutBounds());
                        double y = side.equals("below") ? shown.getMaxY() + 3 : shown.getMinY() - 3;
                        assertTrue(y > menu.getY() && y < menu.getY() + menu.getHeight(), what + ": in the popup's window");
                        if (side.equals("below")) {
                            return new Point2D(shown.getCenterX(), y);
                        }
                        var box = control.localToScreen(control.getLayoutBounds());
                        // UIMenu's list lies over the box
                        return box.contains(box.getCenterX(), y) ? new Point2D(box.getCenterX(), y) : null;
                    });
                    if (point == null) {
                        assertTrue(platform == MobileOs.IOS && !kind.equals("DatePicker"), what + ": over the box");
                        FxPlatform.runAndWait(() -> {
                            if (control instanceof ChoiceBox<?> choice) {
                                choice.hide();
                            } else if (control instanceof MenuButton button) {
                                button.hide();
                            } else {
                                ((ComboBoxBase<?>) control).hide();
                            }
                        });
                        continue;
                    }
                    FxPlatform.runAndWait(() -> {
                        robot.mouseMove(point);
                        robot.mousePress(MouseButton.PRIMARY);
                        robot.mouseRelease(MouseButton.PRIMARY);
                    });
                    FxPlatform.waitForEvents();
                    assertFalse(FxPlatform.runAndWait(() -> isShowing(control)), what + ": closed");
                }
                FxPlatform.runAndWait(() -> robot.mouseMove(0, 0));
            }
        }
    }

    // The popup stays while that finger is down and goes when it lifts. Nothing of the touch gets past the popup's
    // window, and a menu taller than the screen does not scroll with it.
    @Test
    public void touchInAPopupsShadowClosesAtTheLift() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String kind : List.of("ChoiceBox", "MenuButton", "ComboBox", "DatePicker", "tall ChoiceBox")) {
                var what = platform + " " + kind;
                FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
                var control = kind.startsWith("tall") ? tallChoiceBox(2) : FxPlatform.runAndWait(() -> dropDown(kind));
                FxPlatform.showScene(() -> new Scene(new VBox(control)), 393, 600);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var menu = (PopupControl) showingPopup();
                    var popupScene = menu.getScene();
                    var seen = new ArrayList<String>();
                    popupScene.addEventFilter(MouseEvent.ANY, event -> {
                        var type = event.getEventType();
                        if (type == MouseEvent.MOUSE_PRESSED || type == MouseEvent.MOUSE_DRAGGED || type == MouseEvent.MOUSE_RELEASED || type == MouseEvent.MOUSE_CLICKED) {
                            seen.add(type.getName());
                        }
                    });
                    var content = menu.getSkin().getNode();
                    var card = content.localToScene(content.getLayoutBounds());
                    var from = new Point2D(card.getMinX() - 3, card.getCenterY());
                    assertTrue(from.getX() > 0, what + ": in the popup's window");
                    Node row = kind.startsWith("tall") ? menuItem(control, 5) : null;
                    double rowY = row == null ? 0 : sceneY(row);

                    glass(popupScene, platform == MobileOs.IOS ? MouseEvent.MOUSE_ENTERED : MouseEvent.MOUSE_MOVED, from);
                    glass(popupScene, MouseEvent.MOUSE_PRESSED, from);
                    assertTrue(isShowing(control), what + ": open while the finger is down");
                    var to = from.add(0, -DRAG);
                    slide(popupScene, from, to);
                    assertTrue(isShowing(control), what + ": open while the finger moves");
                    if (row != null) {
                        assertEquals(rowY, sceneY(row), 1E-6, what + ": the rows stay");
                    }
                    glass(popupScene, MouseEvent.MOUSE_RELEASED, to);
                    assertFalse(isShowing(control), what + ": closed at the lift");
                    assertEquals(List.of(), seen, what + ": the touch past the popup's window");
                });
            }
        }
    }

    // With the calls of iOS's glass, which sends a touch to the scene before its mouse press and nothing to a window
    // that the press hid. The popup's scene then kept that finger and threw at every touch of a later show.
    @Test
    public void popupCountsItsTouchesAfterATapInItsShadow() throws Exception {
        for (String kind : List.of("ChoiceBox", "MenuButton", "ComboBox", "DatePicker")) {
            var control = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.IOS);
                return dropDown(kind);
            });
            FxPlatform.showScene(() -> new Scene(new VBox(control)), 393, 600);
            FxPlatform.waitForEvents();
            for (String tap : List.of("first", "second", "held")) {
                var what = kind + ", " + tap + " tap in the shadow";
                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var menu = (PopupControl) showingPopup();
                    var content = menu.getSkin().getNode();
                    var card = content.localToScene(content.getLayoutBounds());
                    // on the view of this show
                    var finger = new TouchHoldTest.Finger(menu.getScene());
                    assertDoesNotThrow(() -> {
                        finger.down(new Point2D(card.getCenterX(), card.getMaxY() + 3));
                        if (tap.equals("held")) {
                            // past the long press, after which glass sends no mouse release (TouchHold)
                            finger.longPress();
                            assertTrue(isShowing(control), what + ": open while the finger is down");
                        }
                        finger.lift();
                    }, what);
                    assertFalse(isShowing(control), what + ": closed");
                });
            }
            if (control instanceof ChoiceBox<?> choice) {
                FxPlatform.runAndWait(choice::show);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var row = menuItem(choice, 1);
                    var finger = new TouchHoldTest.Finger(row.getScene());
                    assertDoesNotThrow(() -> {
                        finger.down(sceneCenter(row));
                        finger.lift();
                    }, kind + ", tap on a row");
                    assertEquals("Two", choice.getValue(), kind + ": the row's tap picks");
                });
            }
        }
    }

    private static Control dropDown(String kind) {
        switch (kind) {
            case "MenuButton":
                return new MenuButton("Menu", null, new MenuItem("One"), new MenuItem("Two"));
            case "SplitMenuButton":
                var split = new SplitMenuButton(new MenuItem("One"), new MenuItem("Two"));
                split.setText("Split");
                return split;
            case "DatePicker":
                return new DatePicker(LocalDate.of(2026, 10, 12));
            case "ChoiceBox":
                var choice = new ChoiceBox<String>();
                choice.getItems().addAll("One", "Two");
                return choice;
            default:
                var combo = new ComboBox<String>();
                combo.getItems().addAll("One", "Two");
                return combo;
        }
    }

    private static void show(Control control) {
        if (control instanceof MenuButton button) {
            button.show();
        } else if (control instanceof ChoiceBox<?> choice) {
            choice.show();
        } else {
            ((ComboBoxBase<?>) control).show();
        }
    }

    private static boolean isShowing(Control control) {
        return control instanceof MenuButton button ? button.isShowing()
                : control instanceof ChoiceBox<?> choice ? choice.isShowing() : ((ComboBoxBase<?>) control).isShowing();
    }

    @Test
    public void menusScrollByDragAndHeldArrow() throws Exception {
        var choice = tallChoiceBox(2);
        var button = FxPlatform.runAndWait(() -> {
            var created = new MenuButton("Menu");
            created.getItems().addAll(IntStream.range(0, 40).mapToObj(i -> new MenuItem("Item " + i)).toList());
            return created;
        });
        assertScrolls(choice, choice::show);
        assertScrolls(button, button::show);
    }

    // A tap on an arrow steps it once, a drag that lifts on one leaves it, and a drag after them still scrolls, with
    // the events a phone's glass makes for a touch. The stock arrow scrolls from MOUSE_ENTERED to MOUSE_EXITED. A
    // finger held on an arrow scrolls until it lifts, on iOS as a right press without a release.
    @Test
    public void touchOnAScrollArrowStopsAtTheLift() throws Exception {
        for (boolean ios : new boolean[]{false, true}) {
            var what = ios ? "iOS" : "Android";
            var choice = tallChoiceBox(20);
            FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(choice::show);
            FxPlatform.waitForEvents();
            var item = FxPlatform.runAndWait(() -> menuItem(choice, 20));
            var arrow = FxPlatform.runAndWait(() -> scrollArrow(choice, "menu-down-arrow"));
            var scene = FxPlatform.runAndWait(arrow::getScene);
            var onArrow = FxPlatform.runAndWait(() -> sceneCenter(arrow));

            double opened = FxPlatform.runAndWait(() -> sceneY(item));
            touch(scene, ios, onArrow, onArrow);
            assertEquals(opened - 12, assertStill(item, what + " after a tap on the arrow"), 1E-6, what + " one step");

            touch(scene, ios, FxPlatform.runAndWait(() -> sceneCenter(menuItem(choice, 22))), onArrow);
            assertStill(item, what + " after a drag that lifted on the arrow");

            double before = FxPlatform.runAndWait(() -> sceneY(item));
            var onItem = FxPlatform.runAndWait(() -> sceneCenter(item));
            touch(scene, ios, onItem, onItem.add(0, -DRAG));
            FxPlatform.waitForEvents();
            assertEquals(before - (DRAG - 10), FxPlatform.runAndWait(() -> sceneY(item)), 1, what + " followed the drag");

            double held = FxPlatform.runAndWait(() -> sceneY(item));
            hold(scene, ios, arrow, onArrow);
            double lifted = assertStill(item, what + " after a held arrow");
            assertTrue(lifted < held - 12, what + " scrolled while held");
            assertTrue(FxPlatform.runAndWait(arrow::isVisible), what + " stopped before the end");
            hidePopups();
        }
    }

    // A finger past the start moves the rows by the rubber band in the iOS theme, and they spring back at the lift.
    // Under reduced motion they stay at the edge.
    @Test
    public void menuRubberBandsPastItsEnd() throws Exception {
        var choice = tallChoiceBox(0);
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(choice::show);
        FxPlatform.waitForEvents();
        var item = FxPlatform.runAndWait(() -> menuItem(choice, 3));
        double rest = FxPlatform.runAndWait(() -> sceneY(item));
        double viewport = FxPlatform.runAndWait(() -> ((Rectangle) item.getParent().getClip()).getHeight());
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.ON));
        try {
            var center = FxPlatform.runAndWait(() -> dragDown(item));
            assertEquals(rest + Scrolling.rubberBand(DRAG - 10, viewport), FxPlatform.runAndWait(() -> sceneY(item)), 1E-3,
                    "the rubber band's offset for the finger past the start");
            FxPlatform.runAndWait(() -> fire(item, MouseEvent.MOUSE_RELEASED, center, DRAG));
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> item.getTransforms().isEmpty()));
            assertEquals(rest, FxPlatform.runAndWait(() -> sceneY(item)), 1E-6, "sprung back");
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
        }
        var center = FxPlatform.runAndWait(() -> dragDown(item));
        assertEquals(rest, FxPlatform.runAndWait(() -> sceneY(item)), 1E-6, "at the edge under reduced motion");
        FxPlatform.runAndWait(() -> fire(item, MouseEvent.MOUSE_RELEASED, center, DRAG));
    }

    // Android's stretch past the end keeps the pulled bottom edge and scales the rows away from it, cached, and
    // recedes at the lift. A menu takes the theme's platform whenever it shows, the same one moved its rows by
    // the rubber band in the iOS theme before.
    @Test
    public void menuStretchesPastItsEndInTheAndroidTheme() throws Exception {
        var choice = tallChoiceBox(39);
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
        FxPlatform.waitForEvents();
        try {
            var shifted = showMenuItem(choice, 36);
            FxPlatform.runAndWait(() -> {
                var center = dragUp(shifted);
                assertFalse(shifted.getTransforms().isEmpty(), "moved past the end in the iOS theme");
                assertNull(scale(shifted), "by the rubber band's shift");
                fire(shifted, MouseEvent.MOUSE_RELEASED, center, -DRAG);
            });
            FxPlatform.runAndWait(() -> {
                MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
                choice.hide();
                MobileTheme.setPlatform(MobileOs.ANDROID);
            });
            FxPlatform.waitForEvents();

            var item = showMenuItem(choice, 36);
            double rest = FxPlatform.runAndWait(() -> sceneY(item));
            FxPlatform.runAndWait(() -> {
                var center = dragUp(item);
                var box = item.getParent();
                var clip = (Rectangle) box.getClip();
                double scale = 1 + Scrolling.stretch(DRAG - 10, clip.getHeight());
                double middle = item.getLayoutY() + item.getLayoutBounds().getCenterY();
                double bottom = clip.getY() + clip.getHeight();
                assertEquals(box.localToScene(0, bottom - (bottom - middle) * scale).getY(), sceneY(item), 1E-3,
                        "stretched away from the bottom");
                assertTrue(item.isCache(), "cached while stretched");
                fire(item, MouseEvent.MOUSE_RELEASED, center, -DRAG);
            });
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> item.getTransforms().isEmpty()));
            assertEquals(rest, FxPlatform.runAndWait(() -> sceneY(item)), 1E-6, "receded");
            assertFalse(FxPlatform.runAndWait(item::isCache), "not cached at rest");
        } finally {
            FxPlatform.runAndWait(() -> {
                MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // the row of the item in the choice box's menu once it has opened, with motion on from then on
    private static Node showMenuItem(ChoiceBox<String> choice, int index) {
        FxPlatform.runAndWait(choice::show);
        FxPlatform.waitForEvents();
        return FxPlatform.runAndWait(() -> {
            MobileTheme.animationsProperty().set(MobileTheme.Animations.ON);
            return menuItem(choice, index);
        });
    }

    // The rows run under both arrows to the menu's edge and show through their fade, the stock menu cut the row at
    // an arrow off at the arrow's inner edge. Nothing of them shows past the menu's rounded corners.
    @Test
    public void menuRowsShowUnderTheScrollArrows() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var choice = tallChoiceBox(20);
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(choice::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var box = menuItem(choice, 0).getParent();
                var rows = box.localToScene(box.getClip().getBoundsInLocal());
                var content = (Region) box.getParent();
                var inner = content.localToScene(new BoundingBox(content.snappedLeftInset(), content.snappedTopInset(),
                        content.getWidth() - content.snappedLeftInset() - content.snappedRightInset(),
                        content.getHeight() - content.snappedTopInset() - content.snappedBottomInset()));
                assertTrue(rows.getMinX() >= inner.getMinX() - 1E-6 && rows.getMaxX() <= inner.getMaxX() + 1E-6
                        && rows.getMinY() >= inner.getMinY() - 1E-6 && rows.getMaxY() <= inner.getMaxY() + 1E-6,
                        platform.name() + " rows inside the menu's padding " + rows + " " + inner);
                var clip = (Rectangle) box.getClip();
                double radius = content.getBackground().getFills().getFirst().getRadii().getBottomLeftHorizontalRadius();
                double arc = platform == MobileOs.IOS ? 2 * (radius - content.snappedBottomInset()) : 0;
                assertTrue(platform != MobileOs.IOS || arc > 0, "iOS's menu rounded inside its padding");
                assertEquals(arc, clip.getArcWidth(), 1E-6, platform.name() + " rows rounded as the menu");
                assertEquals(arc, clip.getArcHeight(), 1E-6, platform.name() + " rows rounded as the menu");
                for (String direction : List.of("menu-up-arrow", "menu-down-arrow")) {
                    var what = platform.name() + " " + direction;
                    var arrow = (Region) scrollArrow(choice, direction);
                    var bounds = arrow.localToScene(arrow.getLayoutBounds());
                    assertTrue(rows.getMinY() <= bounds.getMinY() && rows.getMaxY() >= bounds.getMaxY(), what + " over the rows " + rows + " " + bounds);

                    var fade = assertInstanceOf(LinearGradient.class, fill(arrow), what);
                    boolean down = direction.equals("menu-down-arrow");
                    assertEquals(down, fade.getEndY() < fade.getStartY(), what + " from the menu's edge");
                    assertEquals(0, fade.getStops().getLast().getColor().getOpacity(), what + " clear toward the rows");
                }
            });
            hidePopups();
        }
    }

    // a finger from the middle of the node down past the slop, still down
    private static Point2D dragDown(Node node) {
        var center = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
        fire(node, MouseEvent.MOUSE_PRESSED, center, 0);
        for (double dy = 10; dy <= DRAG; dy += 10) {
            fire(node, MouseEvent.MOUSE_DRAGGED, center, dy);
        }
        return center;
    }

    // A finger through the scene in steps of 10 px, as the glass makes it: Android's moves the pointer to the press
    // (and enters the window only at the first touch in it) and leaves it at the lift, iOS's enters the window at the
    // press and exits it after the lift
    private static void touch(Scene scene, boolean ios, Point2D from, Point2D to) {
        FxPlatform.runAndWait(() -> {
            glass(scene, ios ? MouseEvent.MOUSE_ENTERED : MouseEvent.MOUSE_MOVED, from);
            glass(scene, MouseEvent.MOUSE_PRESSED, from);
            int steps = (int) Math.ceil(from.distance(to) / 10);
            for (int i = 1; i <= steps; i++) {
                glass(scene, MouseEvent.MOUSE_DRAGGED, from.add(to.subtract(from).multiply(i / (double) steps)));
            }
            glass(scene, MouseEvent.MOUSE_RELEASED, to);
            if (ios) {
                glass(scene, MouseEvent.MOUSE_EXITED, to);
            }
            return null;
        });
    }

    // a finger held still past iOS's long press, whose glass then presses the right button and sends no release
    private static void hold(Scene scene, boolean ios, Node target, Point2D at) throws Exception {
        FxPlatform.runAndWait(() -> {
            glass(scene, ios ? MouseEvent.MOUSE_ENTERED : MouseEvent.MOUSE_MOVED, at);
            glass(scene, MouseEvent.MOUSE_PRESSED, at);
            return null;
        });
        Thread.sleep(300);
        if (ios) {
            FxPlatform.runAndWait(() -> {
                glass(scene, MouseEvent.MOUSE_ENTERED, at);
                glass(scene, MouseEvent.MOUSE_PRESSED, MouseButton.SECONDARY, at);
                return null;
            });
            Thread.sleep(100);
        }
        FxPlatform.runAndWait(() -> {
            var window = scene.getWindow();
            var point = new TouchPoint(1, TouchPoint.State.RELEASED, at.getX(), at.getY(), window.getX() + scene.getX() + at.getX(),
                    window.getY() + scene.getY() + at.getY(), target, new PickResult(target, at.getX(), at.getY()));
            Event.fireEvent(target, new TouchEvent(TouchEvent.TOUCH_RELEASED, point, List.of(point), 1, false, false, false, false));
            if (!ios) {
                glass(scene, MouseEvent.MOUSE_RELEASED, at);
            }
            return null;
        });
    }

    // picked by the scene, which makes the enter and exit events of the nodes, synthesized as from a touch
    private static void glass(Scene scene, EventType<MouseEvent> type, Point2D at) {
        glass(scene, type, MouseButton.PRIMARY, at);
    }

    private static void glass(Scene scene, EventType<MouseEvent> type, MouseButton pressed, Point2D at) {
        boolean button = type == MouseEvent.MOUSE_PRESSED || type == MouseEvent.MOUSE_DRAGGED || type == MouseEvent.MOUSE_RELEASED;
        boolean down = button && type != MouseEvent.MOUSE_RELEASED;
        double screenX = scene.getWindow().getX() + scene.getX() + at.getX();
        double screenY = scene.getWindow().getY() + scene.getY() + at.getY();
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, at.getX(), at.getY(), screenX, screenY,
                button ? pressed : MouseButton.NONE, 1, false, false, false, false,
                down && pressed == MouseButton.PRIMARY, false, down && pressed == MouseButton.SECONDARY, true,
                pressed == MouseButton.SECONDARY && type == MouseEvent.MOUSE_PRESSED, false, null));
    }

    // where the rows came to rest and stay
    private static double assertStill(Node item, String what) throws Exception {
        FxPlatform.waitForEvents();
        double lifted = FxPlatform.runAndWait(() -> sceneY(item));
        Thread.sleep(300);
        FxPlatform.waitForEvents();
        assertEquals(lifted, FxPlatform.runAndWait(() -> sceneY(item)), 1E-6, what);
        return lifted;
    }

    private static Point2D sceneCenter(Node node) {
        return node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
    }

    @Test
    public void choiceBoxMenuOpensOnTheSelectedItem() throws Exception {
        var choice = tallChoiceBox(20);
        FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(choice::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var menu = menuBounds(choice);
            var item = menuItem(choice, 20);
            var row = item.localToScreen(item.getLayoutBounds());
            assertEquals(menu.getCenterY(), row.getCenterY(), row.getHeight(), "in the middle");
        });
    }

    @Test
    public void datePickerOpensWithoutTheKeyboard() throws Exception {
        var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
        var other = FxPlatform.runAndWait(() -> new Button("Other"));
        var scene = FxPlatform.showScene(() -> new Scene(new VBox(other, date)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            other.requestFocus();
            var arrow = date.lookup(".arrow-button");
            arrow.fireEvent(tap(MouseEvent.MOUSE_PRESSED, arrow));
            arrow.fireEvent(tap(MouseEvent.MOUSE_RELEASED, arrow));
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(date.isShowing());
            assertFalse(date.getEditor().isFocused(), "the editor, which would raise the keyboard");
            assertSame(other, scene.getFocusOwner());
        });
        hidePopups();
    }

    @Test
    public void editableComboBoxOpensWithoutTheKeyboard() throws Exception {
        var combo = FxPlatform.runAndWait(() -> {
            var created = new ComboBox<String>();
            created.getItems().addAll("Apple", "Banana", "Cherry");
            created.setEditable(true);
            return created;
        });
        var fixed = FxPlatform.runAndWait(() -> new ComboBox<String>());
        var other = FxPlatform.runAndWait(() -> new Button("Other"));
        var scene = FxPlatform.showScene(() -> new Scene(new VBox(other, combo, fixed)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(fixed.isFocusTraversable(), "a ComboBox without an editor");
            other.requestFocus();
            var arrow = combo.lookup(".arrow-button");
            arrow.fireEvent(tap(MouseEvent.MOUSE_PRESSED, arrow));
            arrow.fireEvent(tap(MouseEvent.MOUSE_RELEASED, arrow));
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(combo.isShowing());
            assertFalse(combo.getEditor().isFocused(), "the editor, which would raise the keyboard");
            assertSame(other, scene.getFocusOwner());
        });
        hidePopups();
        FxPlatform.runAndWait(() -> {
            var editor = combo.getEditor();
            editor.fireEvent(tap(MouseEvent.MOUSE_PRESSED, editor));
            editor.fireEvent(tap(MouseEvent.MOUSE_RELEASED, editor));
            assertTrue(editor.isFocused(), "a tap on the text types");
        });
    }

    // the editor's setText leaves the caret before the text
    @Test
    public void editableComboBoxPickLeavesTheCaretAtTheEnd() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = comboBox(platform);
            FxPlatform.runAndWait(() -> {
                combo.setEditable(true);
                combo.show();
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                tapOn(cell(popupList(combo), 5));
                assertEquals("Item 5", combo.getEditor().getText(), platform.name());
                assertEquals(6, combo.getEditor().getCaretPosition(), platform + " behind the picked text");
                assertEquals(0, combo.getEditor().getSelection().getLength(), platform.name());
            });
            hidePopups();
        }
    }

    @Test
    public void datePickerAsksForTheKeysOfADate() throws Exception {
        var asked = new HashMap<Node, MobileTheme.Keys>();
        FxPlatform.runAndWait(() -> MobileTheme.setSystemKeyboard(asked::put));
        try {
            var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
            FxPlatform.showScene(() -> new Scene(new VBox(date)), 393, 600);
            FxPlatform.waitForEvents();
            assertEquals(MobileTheme.Keys.DATE, asked.get(date));
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemKeyboard(null));
        }
    }

    @Test
    public void datePickerShowsACalendarThatAPickCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            FxPlatform.showScene(() -> new Scene(new VBox(date)), 393, 600);
            FxPlatform.waitForEvents();
            assertInstanceOf(CalendarDatePickerSkin.class, FxPlatform.runAndWait(date::getSkin), platform.name());
            FxPlatform.runAndWait(date::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var calendar = (CalendarView) showingPopup().getScene().getRoot().lookup(".calendar-view");
                assertNotNull(calendar, platform.name());
                assertEquals(LocalDate.of(2026, 10, 12), calendar.getValue(), platform.name());
                assertEquals(calendar.prefWidth(-1), calendar.getWidth(), 1, platform + " as wide as it wants");
                click(calendar.lookup(".next"));
                assertTrue(date.isShowing(), platform + " a chevron keeps it open");
                click(CalendarViewTest.day(calendar, 20));
                assertEquals(LocalDate.of(2026, 11, 20), date.getValue(), platform.name());
                assertFalse(date.isShowing(), platform + " a pick closes it");
            });
            hidePopups();
        }
    }

    @Test
    public void datePickerCalendarStaysInTheSafeArea() throws Exception {
        var safeArea = new Insets(24, 0, 48, 0);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            // whose calendar of 344 px fits above a field at 400
            MobileTheme.setPlatform(MobileOs.IOS);
        });
        try {
            // below the field, above it, and on the roomier side without room on either
            for (double spacer : new double[]{24, 400, 210}) {
                var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
                var space = FxPlatform.runAndWait(Region::new);
                FxPlatform.runAndWait(() -> space.setMinHeight(spacer));
                var scene = FxPlatform.showScene(() -> new Scene(new VBox(space, date)), 393, 600);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(date::show);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var box = date.localToScreen(date.getLayoutBounds());
                    var calendar = showingPopup().getScene().getRoot().lookup(".calendar-view");
                    var shown = calendar.localToScreen(calendar.getLayoutBounds());
                    double bottom = scene.getWindow().getY() + scene.getY() + scene.getHeight() - safeArea.getBottom();
                    if (spacer == 24) {
                        assertEquals(box.getMaxY(), shown.getMinY(), 1, "below the field");
                    } else if (spacer == 400) {
                        assertEquals(box.getMinY(), shown.getMaxY(), 1, "above the field");
                    } else {
                        assertEquals(bottom, shown.getMaxY(), 1, "above the navigation bar");
                        assertTrue(shown.getMinY() < box.getMaxY(), "over the field");
                    }
                });
                hidePopups();
            }
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    // The calendar icon opens the calendar with the keyboard still up. Without room on either side of the lifted
    // field the calendar lies over it, and the field moves down under it when the keyboard and the page's lift go.
    @Test
    public void datePickerCalendarFollowsItsFieldWhenTheKeyboardGoes() throws Exception {
        var safeArea = new Insets(24, 0, 48, 0);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            MobileTheme.setPlatform(MobileOs.ANDROID);
        });
        try {
            var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
            var page = FxPlatform.runAndWait(() -> {
                var above = new Region();
                above.setMinHeight(900);
                return new ScrollPane(new VBox(above, date));
            });
            FxPlatform.showScene(() -> new Scene(page), 393, 600);
            FxPlatform.waitForEvents();
            var lift = FxPlatform.runAndWait(() -> new KeyboardLift(page));
            FxPlatform.runAndWait(() -> lift.setKeyboard(250, Duration.ZERO, Interpolator.LINEAR));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> page.setVvalue(1));
            FxPlatform.waitForEvents();
            double lifted = FxPlatform.runAndWait(() -> date.localToScreen(date.getLayoutBounds()).getMinY());
            FxPlatform.runAndWait(date::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var calendar = showingPopup().getScene().getRoot().lookup(".calendar-view");
                var shown = calendar.localToScreen(calendar.getLayoutBounds());
                assertTrue(shown.getMaxY() > lifted, "over the lifted field, which has " + shown.getHeight() + " px on neither side");
            });
            FxPlatform.runAndWait(() -> lift.setKeyboard(0, Duration.ZERO, Interpolator.LINEAR));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var box = date.localToScreen(date.getLayoutBounds());
                var calendar = showingPopup().getScene().getRoot().lookup(".calendar-view");
                var shown = calendar.localToScreen(calendar.getLayoutBounds());
                assertTrue(box.getMinY() > lifted + 100, "the field came down with the page, from " + lifted + " to " + box.getMinY());
                assertEquals(box.getMinY(), shown.getMaxY(), 1, "above the field where it is now");
            });
        } finally {
            hidePopups();
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    @Test
    public void datePickerCalendarKeepsAMarginFromTheScreenEdges() throws Exception {
        var safeArea = new Insets(24, 0, 48, 0);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            MobileTheme.setPlatform(MobileOs.ANDROID);
        });
        try {
            // a field at the right edge of the screen, whose calendar is wider than it, then one at the left edge
            for (boolean right : new boolean[]{true, false}) {
                var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
                var column = FxPlatform.runAndWait(() -> new VBox(date));
                FxPlatform.runAndWait(() -> column.setAlignment(right ? Pos.TOP_RIGHT : Pos.TOP_LEFT));
                var scene = FxPlatform.showScene(() -> new Scene(column), 393, 600);
                FxPlatform.waitForEvents();
                var window = scene.getWindow();
                var screen = Screen.getPrimary().getVisualBounds();
                double windowX = FxPlatform.runAndWait(window::getX);
                try {
                    FxPlatform.runAndWait(() -> window.setX(right ? screen.getMaxX() - window.getWidth() : screen.getMinX()));
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(date::show);
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        var box = date.localToScreen(date.getLayoutBounds());
                        var calendar = showingPopup().getScene().getRoot().lookup(".calendar-view");
                        var shown = calendar.localToScreen(calendar.getLayoutBounds());
                        if (right) {
                            assertEquals(screen.getMaxX(), box.getMaxX(), 1, "a field at the right edge");
                            assertEquals(screen.getMaxX() - TextMenu.MARGIN, shown.getMaxX(), 1, "the margin from the right edge");
                        } else {
                            assertEquals(screen.getMinX(), box.getMinX(), 1, "a field at the left edge");
                            assertEquals(screen.getMinX() + TextMenu.MARGIN, shown.getMinX(), 1, "the margin from the left edge");
                        }
                    });
                } finally {
                    hidePopups();
                    // where the other tests expect the one stage
                    FxPlatform.runAndWait(() -> window.setX(windowX));
                }
            }
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    // A calendar that asks for more than the screen's width within the margins, as the S20's 352 dp of 360, shrinks
    // its days to keep both margins
    @Test
    public void datePickerCalendarKeepsBothMarginsOnANarrowScreen() throws Exception {
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
        var scene = FxPlatform.showScene(() -> {
            var created = new Scene(new VBox(date));
            // wider than the headless screen of 1000 px, which cannot be narrowed
            created.getStylesheets().add("data:text/css;base64," + Base64.getEncoder().encodeToString(
                    ".calendar-view > .pages > .month > .day { -fx-pref-width: 160px; }".getBytes(StandardCharsets.UTF_8)));
            return created;
        }, 393, 600);
        FxPlatform.waitForEvents();
        var window = scene.getWindow();
        var screen = Screen.getPrimary().getVisualBounds();
        double windowX = FxPlatform.runAndWait(window::getX);
        try {
            FxPlatform.runAndWait(() -> window.setX(screen.getMinX()));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(date::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var calendar = (Region) showingPopup().getScene().getRoot().lookup(".calendar-view");
                assertTrue(calendar.prefWidth(-1) < 7 * 160, "asked for less than its days' width");
                var shown = calendar.localToScreen(calendar.getLayoutBounds());
                assertEquals(screen.getMinX() + TextMenu.MARGIN, shown.getMinX(), 1, "the margin from the left edge");
                assertEquals(screen.getMaxX() - TextMenu.MARGIN, shown.getMaxX(), 1, "the margin from the right edge");
                var days = calendar.lookupAll(".day").stream()
                        .filter(day -> day.isVisible() && day.getParent().isVisible())
                        .map(day -> day.localToScreen(day.getLayoutBounds()))
                        .toList();
                assertFalse(days.isEmpty(), "days showing");
                for (var day : days) {
                    assertTrue(day.getMinX() >= shown.getMinX() - 1 && day.getMaxX() <= shown.getMaxX() + 1, "a day inside the calendar " + day);
                    assertEquals(days.getFirst().getWidth(), day.getWidth(), 1, "days of one width");
                }
            });
        } finally {
            hidePopups();
            FxPlatform.runAndWait(() -> window.setX(windowX));
        }
    }

    // In landscape, as an iPhone's with the cutout on the left, the menu, list and calendar of a control at either
    // edge stay clear of the side insets by the margin
    @Test
    public void dropDownsStayClearOfTheCutout() throws Exception {
        var safeArea = new Insets(0, 59, 21, 59);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            MobileTheme.setPlatform(MobileOs.IOS);
        });
        try {
            for (boolean right : new boolean[]{false, true}) {
                var choice = choiceBox();
                var combo = FxPlatform.runAndWait(() -> {
                    var created = new ComboBox<String>();
                    created.getItems().addAll("One", "Two", "Three");
                    return created;
                });
                var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
                for (Region control : new Region[]{choice, combo, date}) {
                    var column = FxPlatform.runAndWait(() -> new VBox(control));
                    FxPlatform.runAndWait(() -> column.setAlignment(right ? Pos.TOP_RIGHT : Pos.TOP_LEFT));
                    var scene = FxPlatform.showScene(() -> new Scene(column), 852, 393);
                    FxPlatform.waitForEvents();
                    Runnable show = control == choice ? choice::show : control == combo ? combo::show : date::show;
                    FxPlatform.runAndWait(show);
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        Bounds shown;
                        if (control == choice) {
                            shown = menuBounds(choice);
                        } else {
                            var popup = control == combo ? popupList(combo) : showingPopup().getScene().getRoot().lookup(".calendar-view");
                            shown = popup.localToScreen(popup.getLayoutBounds());
                        }
                        double sceneX = scene.getWindow().getX() + scene.getX();
                        String what = control.getClass().getSimpleName() + (right ? " at the right edge " : " at the left edge ") + shown;
                        if (right) {
                            assertTrue(shown.getMaxX() <= sceneX + scene.getWidth() - safeArea.getRight() - TextMenu.MARGIN + 1, what);
                        } else {
                            assertEquals(sceneX + safeArea.getLeft() + TextMenu.MARGIN, shown.getMinX(), 1, what);
                        }
                    });
                    hidePopups();
                }
            }
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemSafeArea(null));
        }
    }

    @Test
    public void datePickerWithDayCellsKeepsTheStockCalendar() throws Exception {
        var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
        FxPlatform.runAndWait(() -> date.setDayCellFactory(picker -> new DateCell()));
        FxPlatform.showScene(() -> new Scene(new VBox(date)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(date::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var root = showingPopup().getScene().getRoot();
            assertNull(root.lookup(".calendar-view"));
            assertNotNull(root.lookup(".date-picker-popup"));
        });
    }

    @Test
    public void opensWithMotionUnlessReduced() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = FxPlatform.runAndWait(() -> new ComboBox<String>());
            var target = FxPlatform.runAndWait(Region::new);
            var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("One")));
            FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.ON);
                combo.getItems().addAll("One", "Two");
            });
            FxPlatform.showScene(() -> new Scene(new VBox(combo, target)), 393, 600);
            FxPlatform.waitForEvents();
            // UIMenu grows from 0.6, Material's menu expands from half its height
            double fromX = platform == MobileOs.IOS ? 0.6 : 1;
            double fromY = platform == MobileOs.IOS ? 0.6 : 0.5;
            assertOpensWithMotion(platform + " ComboBox", combo::show, combo::hide, fromX, fromY);
            assertOpensWithMotion(platform + " ContextMenu", () -> menu.show(target, 0, 0), menu::hide, fromX, fromY);

            FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                combo.show();
                var popupRoot = showingPopup().getScene().getRoot();
                assertNull(scale(popupRoot), platform + " reduced motion");
                assertEquals(1, popupRoot.getOpacity(), 1E-6, platform + " reduced motion");
                assertFalse(popupRoot.isCache(), platform + " reduced motion");
                combo.hide();
            });
        }
    }

    @Test
    public void growsFromOneEdgeOfATallControl() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var target = FxPlatform.runAndWait(Region::new);
            var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("One"), new MenuItem("Two"), new MenuItem("Three")));
            FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.ON);
                target.setMinHeight(400);
            });
            FxPlatform.showScene(() -> new Scene(new VBox(target)), 393, 600);
            FxPlatform.waitForEvents();
            // the control's middle a little below the middle of the menu, where the scale of the old placement flipped the edge
            double height = FxPlatform.runAndWait(() -> {
                menu.show(target, 0, 0);
                double measured = menu.getScene().getRoot().getLayoutBounds().getHeight();
                menu.hide();
                return measured;
            });
            var pivots = new ArrayList<Double>();
            var root = FxPlatform.runAndWait(() -> {
                var middle = target.localToScreen(target.getLayoutBounds().getCenterX(), target.getLayoutBounds().getCenterY());
                menu.show(target, middle.getX(), middle.getY() - 0.6 * height);
                var popupRoot = menu.getScene().getRoot();
                var scale = scale(popupRoot);
                assertNotNull(scale, platform.name());
                pivots.add(scale.getPivotY());
                scale.pivotYProperty().addListener((obs, old, value) -> pivots.add(value.doubleValue()));
                return popupRoot;
            });
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> scale(root) == null));
            assertEquals(List.of(height), pivots, platform.name() + " from the bottom edge in every pulse");
            hidePopups();
        }
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    // the root of the popup starts scaled and transparent and ends without the scale
    private static void assertOpensWithMotion(String what, Runnable show, Runnable hide, double scaleX, double scaleY) throws Exception {
        var root = FxPlatform.runAndWait(() -> {
            show.run();
            var popupRoot = showingPopup().getScene().getRoot();
            var scale = scale(popupRoot);
            assertNotNull(scale, what);
            assertEquals(scaleX, scale.getX(), 1E-6, what);
            assertEquals(scaleY, scale.getY(), 1E-6, what);
            assertEquals(0, popupRoot.getOpacity(), 1E-6, what);
            assertTrue(popupRoot.isCache(), what + " cached while it opens");
            assertEquals(CacheHint.SCALE, popupRoot.getCacheHint(), what);
            return popupRoot;
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> scale(root) == null));
        FxPlatform.runAndWait(() -> {
            assertEquals(1, root.getOpacity(), 1E-6, what);
            assertFalse(root.isCache(), what + " not cached at rest");
            assertEquals(CacheHint.DEFAULT, root.getCacheHint(), what);
            hide.run();
        });
    }

    private static ChoiceBox<String> choiceBox() {
        return FxPlatform.runAndWait(() -> {
            var choice = new ChoiceBox<String>();
            choice.getItems().addAll("One", "Two", "Three", "Four");
            choice.getSelectionModel().select(1);
            return choice;
        });
    }

    // a finger's drag moves the rows past the slop, a finger held on the arrow keeps them moving until it lifts,
    // and a touch screen's own scroll events leave them
    private static void assertScrolls(Node owner, Runnable show) throws Exception {
        FxPlatform.showScene(() -> new Scene(new VBox(owner)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(show);
        FxPlatform.waitForEvents();
        var item = FxPlatform.runAndWait(() -> menuItem(owner, 5));
        double opened = FxPlatform.runAndWait(() -> sceneY(item));
        FxPlatform.runAndWait(() -> fire(item, MouseEvent.MOUSE_RELEASED, dragUp(item), -DRAG));
        FxPlatform.waitForEvents();
        double dragged = FxPlatform.runAndWait(() -> sceneY(item));
        assertEquals(opened - (DRAG - 10), dragged, 1, owner + " followed the finger from where it left the slop");

        var arrow = FxPlatform.runAndWait(() -> scrollArrow(owner, "menu-down-arrow"));
        var center = FxPlatform.runAndWait(() -> arrow.localToScene(arrow.getLayoutBounds().getCenterX(), arrow.getLayoutBounds().getCenterY()));
        FxPlatform.runAndWait(() -> fire(arrow, MouseEvent.MOUSE_PRESSED, center, 0));
        // scrolled while held, three of its steps
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> sceneY(item) < dragged - 3 * 12));
        FxPlatform.runAndWait(() -> fire(arrow, MouseEvent.MOUSE_RELEASED, center, 0));
        FxPlatform.waitForEvents();
        double held = FxPlatform.runAndWait(() -> sceneY(item));
        Thread.sleep(200);
        FxPlatform.waitForEvents();
        assertEquals(held, FxPlatform.runAndWait(() -> sceneY(item)), 1E-6, owner + " stopped at the lift");
        assertTrue(FxPlatform.runAndWait(() -> arrow.getScene().getWindow().isShowing()), owner + " still open");

        FxPlatform.runAndWait(() -> {
            var content = arrow.getParent();
            Event.fireEvent(content, new ScrollEvent(ScrollEvent.SCROLL, center.getX(), center.getY(), center.getX(), center.getY(),
                    false, false, false, false, true, false, 0, -100, 0, -100,
                    ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.NONE, 0, 1, null));
        });
        FxPlatform.waitForEvents();
        assertEquals(held, FxPlatform.runAndWait(() -> sceneY(item)), 1E-6, owner + " left alone by a touch screen's scroll");
        FxPlatform.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    private static double sceneY(Node node) {
        return node.localToScene(node.getLayoutBounds()).getCenterY();
    }

    // the stock menu's visible arrow with the given child
    private static Node scrollArrow(Node owner, String direction) {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == owner) {
                for (Node arrow : menu.getSkin().getNode().lookupAll(".scroll-arrow")) {
                    if (arrow.isVisible() && arrow.lookup("." + direction) != null) {
                        return arrow;
                    }
                }
            }
        }
        throw new AssertionError("no " + direction);
    }

    // 40 items, more than the screen's height
    private static ChoiceBox<String> tallChoiceBox(int selected) {
        return FxPlatform.runAndWait(() -> {
            var created = new ChoiceBox<String>();
            created.getItems().addAll(IntStream.range(0, 40).mapToObj(i -> "Item " + i).toList());
            created.getSelectionModel().select(selected);
            return created;
        });
    }

    // longer than its ten visible rows, the third one selected
    private static ComboBox<String> comboBox(MobileOs platform) throws Exception {
        var combo = FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            var created = new ComboBox<String>();
            created.getItems().addAll(IntStream.range(0, 30).mapToObj(i -> "Item " + i).toList());
            created.getSelectionModel().select(2);
            return created;
        });
        FxPlatform.showScene(() -> new Scene(new VBox(combo)), 393, 600);
        FxPlatform.waitForEvents();
        assertInstanceOf(ScrollingComboBoxSkin.class, FxPlatform.runAndWait(combo::getSkin), platform.name());
        return combo;
    }

    @SuppressWarnings("unchecked")
    private static ListView<String> popupList(ComboBox<String> combo) {
        return (ListView<String>) ((ComboBoxListViewSkin<String>) combo.getSkin()).getPopupContent();
    }

    private static ListCell<?> cell(ListView<?> list, int index) {
        for (Node node : list.lookupAll(".list-cell")) {
            if (node instanceof ListCell<?> cell && cell.getIndex() == index && cell.isVisible()
                    && cell.getParent() != null && cell.getParent().getStyleClass().contains("sheet")) {
                return cell;
            }
        }
        throw new AssertionError("no cell " + index);
    }

    // the row of an item in the menu of a ChoiceBox or MenuButton
    private static Node menuItem(Node owner, int index) {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == owner) {
                return List.copyOf(menu.getSkin().getNode().lookupAll(".menu-item")).get(index);
            }
        }
        throw new AssertionError("no menu showing");
    }

    // a finger from the middle of the node up past the slop, still down
    private static Point2D dragUp(Node node) {
        var center = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
        fire(node, MouseEvent.MOUSE_PRESSED, center, 0);
        for (double dy = 10; dy <= DRAG; dy += 10) {
            fire(node, MouseEvent.MOUSE_DRAGGED, center, -dy);
        }
        return center;
    }

    // with a finger's jitter within the slop
    private static void tapOn(Node node) {
        var center = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
        fire(node, MouseEvent.MOUSE_PRESSED, center, 0);
        fire(node, MouseEvent.MOUSE_DRAGGED, center, 3);
        fire(node, MouseEvent.MOUSE_RELEASED, center, 3);
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Node target, EventType<MouseEvent> type, Point2D scene, double dy) {
        double x = scene.getX(), y = scene.getY() + dy;
        Event.fireEvent(target, new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // the row's or part's background, transparent without one
    private static Paint fill(Node node) {
        node.applyCss();
        var background = ((Region) node).getBackground();
        return background == null || background.getFills().isEmpty() ? Color.TRANSPARENT : background.getFills().get(0).getFill();
    }

    // UIButton's capsule on the screen as the iOS theme draws it, 5 pt inside the top and the bottom of the control:
    // 34 pt in the 44 pt touch target
    private static Bounds capsule(Control control) {
        var box = control.localToScreen(control.getLayoutBounds());
        return new BoundingBox(box.getMinX(), box.getMinY() + 5, box.getWidth(), box.getHeight() - 10);
    }

    // the menu itself on the screen, without the shadow around it
    private static Bounds menuBounds(ChoiceBox<?> choice) {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == choice) {
                Node content = menu.getSkin().getNode();
                return content.localToScreen(content.getLayoutBounds());
            }
        }
        throw new AssertionError("no menu showing");
    }

    private static PopupWindow showingPopup() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof PopupWindow && window.isShowing())
                .map(window -> (PopupWindow) window)
                .findFirst()
                .orElseThrow();
    }

    private static Scale scale(Node root) {
        return root.getTransforms().stream()
                .filter(transform -> transform instanceof Scale)
                .map(transform -> (Scale) transform)
                .findFirst()
                .orElse(null);
    }

    // with the click that a real press and release make, which the popup hides on unless it is consumed
    private static void click(Node node) {
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
            node.fireEvent(tap(type, node));
        }
    }

    private static MouseEvent tap(EventType<MouseEvent> type, Node node) {
        var scene = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    private static final double DRAG = 100;

}
