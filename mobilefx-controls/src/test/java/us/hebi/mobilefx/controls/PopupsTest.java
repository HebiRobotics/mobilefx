package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.application.ColorScheme;
import javafx.collections.FXCollections;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAction;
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
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.control.skin.DatePickerSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.robot.Robot;
import javafx.stage.PopupWindow;
import javafx.stage.Screen;
import javafx.stage.Window;
import javafx.util.Duration;
import javafx.util.StringConverter;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.time.LocalDate;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The stock popup windows that the controls open without a {@link MobileRoot}, as an installed theme shows them. A menu
 * opens at the press on iOS and at the lift on Android, and a list opens at its selected item. The row under a finger
 * lights up, and a finger that scrolls a list picks nothing. The calendar of a DatePicker and the list of an editable
 * ComboBox open without the keyboard. Also covers the width of the box (-mobile-sizing-strategy) and CSS warnings inside the
 * popups. JavaFX decides where the windows open, how they move, and what a touch beside them does.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Tag("theme-install")
public class PopupsTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    @AfterEach
    public void hidePopups() {
        FxTestToolkit.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void choiceBoxOpensAboveWithoutRoomBelow() throws Exception {
        var choice = choiceBox();
        var spacer = FxTestToolkit.runAndWait(Region::new);
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxTestToolkit.runAndWait(() -> spacer.setMinHeight(500));
        var scene = FxTestToolkit.showScene(() -> new Scene(new VBox(spacer, choice)), 393, 600);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var window = scene.getWindow();
            window.setY(Screen.getPrimary().getVisualBounds().getMaxY() - window.getHeight());
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(choice::show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var box = choice.localToScreen(choice.getLayoutBounds());
            assertEquals(box.getMinY(), menuBounds(choice).getMaxY(), 1);
        });
        hidePopups();
    }

    @FxTest
    public void choiceBoxKeepsItsWidthWhenItOpens() throws Exception {
        var choice = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            var created = new ChoiceBox<String>();
            // the menu wider than the box
            created.getItems().addAll("Buttons", "Navigation", "A page with a much longer name");
            created.getSelectionModel().select(1);
            return created;
        });
        FxTestToolkit.showScene(() -> new Scene(new VBox(choice)), 393, 600);
        FxTestToolkit.waitForEvents();
        double closed = FxTestToolkit.runAndWait(choice::getWidth);
        FxTestToolkit.runAndWait(choice::show);
        FxTestToolkit.waitForEvents();
        double open = FxTestToolkit.runAndWait(choice::getWidth);
        assertTrue(FxTestToolkit.runAndWait(() -> menuBounds(choice).getWidth()) > closed, "a menu wider than the box");
        hidePopups();
        FxTestToolkit.waitForEvents();
        assertEquals(closed, open, 1E-6, "open");
        assertEquals(closed, FxTestToolkit.runAndWait(choice::getWidth), 1E-6, "closed again");
    }

    @FxTest
    public void comboBoxKeepsItsWidthWhenItOpens() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            // a row much wider than the box, and rows about as wide as it
            for (var items : List.of(List.of("Buttons", "Navigation", "A page with a much longer name"), List.of("Apple", "Banana", "Cherry"))) {
                var combo = FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    var created = new ComboBox<String>();
                    created.getItems().addAll(items);
                    created.getSelectionModel().select(1);
                    return created;
                });
                FxTestToolkit.showScene(() -> new Scene(new VBox(combo)), 393, 600);
                FxTestToolkit.waitForEvents();
                var what = platform + " " + items;
                double closed = FxTestToolkit.runAndWait(combo::getWidth);
                FxTestToolkit.runAndWait(combo::show);
                FxTestToolkit.waitForEvents();
                // the box is measured again at its next layout, as after a pick
                FxTestToolkit.runAndWait(combo::requestLayout);
                FxTestToolkit.waitForEvents();
                double open = FxTestToolkit.runAndWait(combo::getWidth);
                assertTrue(FxTestToolkit.runAndWait(() -> popupList(combo).getWidth()) >= closed, what + " a list as wide as the box or wider");
                hidePopups();
                FxTestToolkit.runAndWait(combo::requestLayout);
                FxTestToolkit.waitForEvents();
                assertEquals(closed, open, 1E-6, what + " open");
                assertEquals(closed, FxTestToolkit.runAndWait(combo::getWidth), 1E-6, what + " closed again");
            }
        }
    }

    @FxTest
    public void boxWidthFollowsThePlatform() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean combo : new boolean[]{true, false}) {
                var what = platform + (combo ? " ComboBox" : " ChoiceBox");
                double[] selected = boxWidths(platform, combo, false, "-mobile-sizing-strategy: selected");
                double[] widest = boxWidths(platform, combo, false, "-mobile-sizing-strategy: widest");
                // UIKit's pop-up button, as wide as the selected title
                assertTrue(selected[0] < selected[1] && selected[1] < selected[2], what + " selected " + List.of(selected[0], selected[1], selected[2]));
                assertEquals(selected[0], selected[3], 1E-6, what + " selected, open");
                assertEquals(selected[0], selected[4], 1E-6, what + " selected, closed again");
                // Android's Spinner, as wide as the widest item whatever is selected
                for (int i = 0; i < 5; i++) {
                    assertEquals(widest[0], widest[i], 1E-6, what + " widest " + i);
                }
                assertEquals(selected[2], widest[0], 1E-6, what + " widest");
                if (combo) {
                    assertTrue(selected[5] >= selected[3] - 1, what + " selected, a popup of " + selected[5] + " under a box of " + selected[3]);
                    assertTrue(widest[5] >= widest[3] - 1, what + " widest, a popup of " + widest[5] + " under a box of " + widest[3]);
                }
                // the default of the theme, which the app style above overrides on either platform
                assertArrayEquals(platform.isIos() ? selected : widest, boxWidths(platform, combo, false, null), 1E-6, what + " by its theme");
            }
            double[] editable = boxWidths(platform, true, true, null);
            for (int i = 0; i < 5; i++) {
                assertEquals(editable[0], editable[i], 1E-6, platform + " editable ComboBox " + i);
            }
        }
    }

    // The width of the box with each of its three items selected, then with the first item again while open and after
    // closing, and the width of its popup
    private double[] boxWidths(MobileOs platform, boolean combo, boolean editable, String style) throws Exception {
        var items = List.of("Buttons", "Navigation", "A page with a longer name");
        Control box = FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.showScene(() -> new Scene(new VBox(box)), 393, 600);
        double[] widths = new double[6];
        for (int i = 0; i < 4; i++) {
            int index = i % 3;
            FxTestToolkit.runAndWait(() -> {
                if (box instanceof ComboBox<?> comboBox) {
                    comboBox.getSelectionModel().select(index);
                } else {
                    ((ChoiceBox<?>) box).getSelectionModel().select(index);
                }
            });
            FxTestToolkit.waitForEvents();
            if (i < 3) {
                widths[i] = FxTestToolkit.runAndWait(box::getWidth);
            }
        }
        FxTestToolkit.runAndWait(() -> {
            if (box instanceof ComboBox<?> comboBox) {
                comboBox.show();
            } else {
                ((ChoiceBox<?>) box).show();
            }
        });
        FxTestToolkit.waitForEvents();
        // the box is measured again at its next layout, as after a pick
        FxTestToolkit.runAndWait(box::requestLayout);
        FxTestToolkit.waitForEvents();
        widths[3] = FxTestToolkit.runAndWait(box::getWidth);
        widths[5] = FxTestToolkit.runAndWait(() -> box instanceof ChoiceBox<?> choiceBox
                ? menuBounds(choiceBox).getWidth()
                : ((ComboBoxListViewSkin<?>) box.getSkin()).getPopupContent().getLayoutBounds().getWidth());
        hidePopups();
        FxTestToolkit.runAndWait(box::requestLayout);
        FxTestToolkit.waitForEvents();
        widths[4] = FxTestToolkit.runAndWait(box::getWidth);
        return widths;
    }

    // On iOS the picker has the compact style of UIDatePicker, with no text entry and no arrow, and is as wide as the
    // date. The docked picker on Android keeps the outlined text field.
    @FxTest
    public void datePickerFollowsThePlatform() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var date = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                return new DatePicker(LocalDate.of(2026, 5, 4));
            });
            FxTestToolkit.showScene(() -> new Scene(new VBox(date)), 393, 600);
            FxTestToolkit.waitForEvents();
            double shortDate = FxTestToolkit.runAndWait(date::getWidth);
            FxTestToolkit.runAndWait(() -> date.setValue(LocalDate.of(2026, 12, 31)));
            FxTestToolkit.waitForEvents();
            double longDate = FxTestToolkit.runAndWait(date::getWidth);
            double arrow = FxTestToolkit.runAndWait(() -> ((Region) date.lookup(".arrow-button")).getWidth());
            if (platform.isIos()) {
                assertFalse(date.isEditable(), "iOS takes no text");
                assertEquals(0, arrow, 1E-6, "iOS has no arrow");
                assertTrue(shortDate < longDate, "iOS as wide as its date: " + shortDate + " for May 4, " + longDate + " for Dec 31");
                assertTrue(longDate < 200, "iOS no wider than its date: " + longDate);
            } else {
                assertTrue(date.isEditable(), "Android types the date");
                assertTrue(arrow > 0, "Android has its button");
                assertEquals(shortDate, longDate, 1E-6, "Android keeps its width");
                assertEquals(56, FxTestToolkit.runAndWait(date::getHeight), 1E-6, "Android's outlined field");
            }
        }
        // a DatePicker that the app made read-only stays read-only, and the other one is editable again with a
        // different skin
        var pickers = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            var readOnly = new DatePicker(LocalDate.of(2026, 5, 4));
            readOnly.setEditable(false);
            return List.of(readOnly, new DatePicker(LocalDate.of(2026, 5, 4)));
        });
        FxTestToolkit.showScene(() -> new Scene(new VBox(pickers.get(0), pickers.get(1))), 393, 600);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(pickers.get(1).isEditable());
            pickers.forEach(picker -> picker.setSkin(new DatePickerSkin(picker)));
            assertFalse(pickers.get(0).isEditable(), "the app's");
            assertTrue(pickers.get(1).isEditable(), "the skin's");
        });
    }

    // the compact style of UIDatePicker shows the medium date, and the Android field shows the short one
    @FxTest
    public void datePickerTextFollowsThePlatform() throws Exception {
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.Category.FORMAT, Locale.US);
        try {
            var date = LocalDate.of(2026, 10, 11);
            var pickers = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.IOS);
                var ios = new DatePicker(date);
                var own = new DatePicker(date);
                own.setConverter(new StringConverter<>() {
                    @Override
                    public String toString(LocalDate value) {
                        return "own " + value;
                    }

                    @Override
                    public LocalDate fromString(String text) {
                        return null;
                    }
                });
                MobileTheme.setPlatform(MobileOs.ANDROID);
                return List.of(ios, own);
            });
            FxTestToolkit.showScene(() -> new Scene(new VBox(pickers.get(0), pickers.get(1))), 393, 600);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals("10/11/2026", pickers.get(0).getEditor().getText(), "Android");
                // the skin uses the platform that the theme has when the skin is created, and a platform switch creates
                // a new skin
                MobileTheme.setPlatform(MobileOs.IOS);
                assertEquals("Oct 11, 2026", pickers.get(0).getEditor().getText());
                assertEquals("own 2026-10-11", pickers.get(1).getEditor().getText(), "the app's converter");
                pickers.get(0).setSkin(new DatePickerSkin(pickers.get(0)));
                assertEquals("10/11/2026", pickers.get(0).getEditor().getText(), "the stock skin's");
            });
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, locale);
        }
    }

    // In English (Austria) the compact text of UIDatePicker is the medium date of iOS, "14.10.2026". The CLDR data of
    // the JDK has "14 Oct 2026".
    @FxTest
    public void datePickerTextFromTheSystem() {
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("en-AT"));
        try {
            var date = LocalDate.of(2026, 10, 14);
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.IOS);
                var picker = new DatePicker(date);
                picker.setSkin(new CalendarDatePickerSkin(picker));
                assertEquals("14 Oct 2026", picker.getEditor().getText(), "the JDK's");
                // the stock skin in between restores the stock converter, which the next skin replaces
                picker.setSkin(new DatePickerSkin(picker));
                SystemServices.setSystemDateTimePatterns((dateStyle, timeStyle) -> dateStyle == FormatStyle.MEDIUM ? "dd.MM.y" : null);
                picker.setSkin(new CalendarDatePickerSkin(picker));
                assertEquals("14.10.2026", picker.getEditor().getText());
                assertEquals(LocalDate.of(2026, 3, 1), picker.getConverter().fromString("01.03.2026"));
                picker.setSkin(new DatePickerSkin(picker));
                SystemServices.setSystemDateTimePatterns((dateStyle, timeStyle) -> "dd.MM.y b");
                picker.setSkin(new CalendarDatePickerSkin(picker));
                assertEquals("14 Oct 2026", picker.getEditor().getText(), "the JDK's for a letter java.time does not know");
            });
        } finally {
            SystemServices.setSystemDateTimePatterns(null);
            Locale.setDefault(Locale.Category.FORMAT, locale);
        }
    }

    @FxTest
    public void choiceBoxArrowClearsALongLabel() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (double maxWidth : new double[]{Region.USE_COMPUTED_SIZE, 120}) {
                var choice = FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    var created = new ChoiceBox<String>();
                    created.getItems().addAll("Buttons", "Navigation drawer", "Medium title scrolled");
                    created.getSelectionModel().select(0);
                    created.setMaxWidth(maxWidth);
                    return created;
                });
                FxTestToolkit.showScene(() -> new Scene(new VBox(choice)), 393, 600);
                FxTestToolkit.waitForEvents();
                for (int index : new int[]{1, 2}) {
                    FxTestToolkit.runAndWait(() -> choice.getSelectionModel().select(index));
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> {
                        var what = platform + " " + choice.getValue() + " in " + choice.getWidth();
                        var text = choice.lookup(".label > .text");
                        var textEnd = choice.sceneToLocal(text.localToScene(text.getBoundsInLocal())).getMaxX();
                        // the shape of the arrow is drawn at its original size around the middle of its region, without
                        // scaling
                        var arrow = (Region) choice.lookup(".open-button > .arrow");
                        double arrowStart = choice.sceneToLocal(Nodes.getSceneBounds(arrow)).getCenterX()
                                - arrow.getShape().getLayoutBounds().getWidth() / 2;
                        assertTrue(arrowStart > textEnd, what + ": the arrow from " + arrowStart + ", the text to " + textEnd);
                        assertTrue(arrowStart < choice.getWidth(), what + " inside the box");
                    });
                }
            }
        }
    }

    @FxTest
    public void splitMenuButtonArrowClearsAfterItsMenu() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var split = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                var created = new SplitMenuButton(new MenuItem("One"), new MenuItem("Two"));
                created.setText("Split");
                return created;
            });
            FxTestToolkit.showScene(() -> new Scene(new VBox(split)), 393, 600);
            FxTestToolkit.waitForEvents();
            var robot = FxTestToolkit.runAndWait(Robot::new);
            var arrow = FxTestToolkit.runAndWait(() -> (Region) split.lookup(".arrow-button"));
            for (String close : List.of("back", "pick")) {
                var what = platform + " after " + close;
                FxTestToolkit.runAndWait(() -> {
                    robot.mouseMove(arrow.localToScreen(arrow.getLayoutBounds().getCenterX(), arrow.getLayoutBounds().getCenterY()));
                    robot.mousePress(MouseButton.PRIMARY);
                    robot.mouseRelease(MouseButton.PRIMARY);
                });
                FxTestToolkit.waitForEvents();
                assertTrue(FxTestToolkit.runAndWait(split::isShowing), what + ": open");
                FxTestToolkit.runAndWait(() -> {
                    if (close.equals("back")) {
                        split.hide();
                    } else {
                        tapOn(menuItem(split, 1));
                    }
                });
                FxTestToolkit.waitForEvents();
                // A touch leaves :hover where it opened the menu. On the headless platform the menu window took it, so
                // the robot puts it back.
                FxTestToolkit.runAndWait(() -> robot.mouseMove(arrow.localToScreen(arrow.getLayoutBounds().getCenterX(), arrow.getLayoutBounds().getCenterY())));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertFalse(split.isShowing(), what);
                    assertTrue(split.isHover(), what + ": hover");
                    assertEquals(Color.TRANSPARENT, fill(arrow), what);
                    assertEquals(1, arrow.getOpacity(), 1E-6, what);
                });
            }
            FxTestToolkit.runAndWait(() -> robot.mouseMove(0, 0));
        }
    }

    // The label of a SplitMenuButton is a button, so it fires the action at the lift and opens no menu. The arrow opens
    // the menu and fires nothing. Without a MobileRoot this is the window of the stock menu.
    @FxTest
    public void splitMenuButtonLabelFiresItsAction() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var fired = new ArrayList<String>();
            var split = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                var created = (SplitMenuButton) dropDown("SplitMenuButton");
                created.setOnAction(event -> fired.add("action"));
                return created;
            });
            var scene = FxTestToolkit.showScene(() -> new Scene(new VBox(split)), 393, 600);
            FxTestToolkit.waitForEvents();
            var onLabel = FxTestToolkit.runAndWait(() -> sceneCenter(split.lookup(".label")));
            var onArrow = FxTestToolkit.runAndWait(() -> sceneCenter(split.lookup(".arrow-button")));
            FxTestToolkit.runAndWait(() -> {
                glass(scene, MouseEvent.MOUSE_MOVED, onLabel);
                FakeTouch.press(scene, onLabel.getX(), onLabel.getY());
                assertTrue(split.isArmed(), platform + ": pressed while held");
                FakeTouch.release(scene, onLabel.getX(), onLabel.getY());
                assertEquals(List.of("action"), fired, platform + ": fired at the lift, once");
                assertFalse(split.isArmed(), platform.name());
                assertFalse(split.isShowing(), platform + ": the label opens nothing");
                fired.clear();
            });
            touch(scene, platform.isIos(), onArrow, onArrow);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(split.isShowing(), platform + ": the arrow opens the menu");
                assertNotNull(menuItem(split, 1), platform + ": in its window");
                assertEquals(List.of(), fired, platform + ": the arrow fires nothing");
            });
            hidePopups();
        }
    }

    @FxTest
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
                    FxTestToolkit.runAndWait(() -> {
                        MobileTheme.setPlatform(platform);
                        MobileTheme.appearanceProperty().set(appearance);
                    });
                    var combo = FxTestToolkit.runAndWait(() -> new ComboBox<String>());
                    var date = FxTestToolkit.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
                    var choice = choiceBox();
                    var menuButton = FxTestToolkit.runAndWait(() -> new MenuButton("Menu", null, new MenuItem("One")));
                    FxTestToolkit.runAndWait(() -> combo.getItems().addAll("One", "Two"));
                    FxTestToolkit.showScene(() -> new Scene(new VBox(combo, date, choice, menuButton)), 393, 600);
                    FxTestToolkit.waitForEvents();
                    for (Runnable show : new Runnable[]{combo::show, date::show, choice::show, menuButton::show}) {
                        FxTestToolkit.runAndWait(show);
                        FxTestToolkit.waitForEvents();
                        hidePopups();
                    }
                }
            }
        } finally {
            logger.removeHandler(handler);
        }
        assertEquals(List.of(), warnings);
    }

    @FxTest
    public void comboBoxListScrollsWithoutPicking() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = comboBox(platform);
            FxTestToolkit.runAndWait(combo::show);
            FxTestToolkit.waitForEvents();
            var list = FxTestToolkit.runAndWait(() -> popupList(combo));
            var cell = FxTestToolkit.runAndWait(() -> cell(list, 5));
            var center = FxTestToolkit.runAndWait(() -> dragUp(cell));
            // held still, so no fling outlives the test
            FxTestToolkit.advance(Duration.millis(150));
            FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void comboBoxRowLitUnderTheFingerOnly() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = comboBox(platform);
            FxTestToolkit.runAndWait(combo::show);
            FxTestToolkit.waitForEvents();
            // a touch leaves :hover on the row it lifted from
            var robot = FxTestToolkit.runAndWait(Robot::new);
            FxTestToolkit.runAndWait(() -> {
                var row = cell(popupList(combo), 6);
                robot.mouseMove(row.localToScreen(row.getLayoutBounds().getCenterX(), row.getLayoutBounds().getCenterY()));
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void comboBoxTapPicksAndCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = comboBox(platform);
            // the second tap is on the row that is already selected
            for (int tap = 0; tap < 2; tap++) {
                FxTestToolkit.runAndWait(combo::show);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    tapOn(cell(popupList(combo), 5));
                    assertEquals("Item 5", combo.getValue(), platform.name());
                    assertFalse(combo.isShowing(), platform + " closed, also on the row that was selected");
                });
                FxTestToolkit.waitForEvents();
            }
        }
    }

    // a double tap with a screen reader selects the row and fires the list, as AccessibleTree in the reader bridge does
    @FxTest
    public void comboBoxReaderChoiceCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean editable : new boolean[]{false, true}) {
                var combo = comboBox(platform);
                FxTestToolkit.runAndWait(() -> {
                    combo.setEditable(editable);
                    combo.show();
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var list = popupList(combo);
                    list.executeAccessibleAction(AccessibleAction.SET_SELECTED_ITEMS, FXCollections.observableArrayList(cell(list, 5)));
                    list.executeAccessibleAction(AccessibleAction.FIRE);
                    String what = platform + (editable ? " editable" : "");
                    assertEquals("Item 5", combo.getValue(), what);
                    assertFalse(combo.isShowing(), what + " closed");
                    if (editable) {
                        assertEquals(6, combo.getEditor().getCaretPosition(), what + " behind the picked text");
                    }
                });
                hidePopups();
            }
        }
    }

    @FxTest
    public void comboBoxListOpensOnTheSelectedItem() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = comboBox(platform);
            FxTestToolkit.runAndWait(() -> combo.getSelectionModel().select(20));
            FxTestToolkit.runAndWait(combo::show);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> assertVisible(popupList(combo), 20));
            hidePopups();
        }
    }

    // the row with this index is completely inside the list
    private static void assertVisible(ListView<?> list, int index) {
        var shown = list.localToScreen(list.getLayoutBounds());
        var row = list.lookupAll(".list-cell").stream()
                .filter(node -> node instanceof ListCell<?> cell && cell.getIndex() == index && cell.isVisible())
                .map(node -> node.localToScreen(node.getLayoutBounds()))
                .filter(bounds -> bounds != null && bounds.getMinY() >= shown.getMinY() - 1 && bounds.getMaxY() <= shown.getMaxY() + 1)
                .findFirst();
        assertTrue(row.isPresent(), "row " + index + " in the list");
    }

    // The list and the calendar have no owner node, so a press on the box that opened them hides them, like a press
    // beside it
    @FxTest
    public void tapOnTheBoxOfAnOpenPopupCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String kind : List.of("MenuButton", "DatePicker", "ChoiceBox", "ComboBox")) {
                var control = FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    return dropDown(kind);
                });
                var scene = FxTestToolkit.showScene(() -> new Scene(new VBox(control)), 393, 600);
                FxTestToolkit.waitForEvents();
                // Android's text field types the date, its button opens the calendar. iOS's compact date has no button.
                boolean field = kind.equals("DatePicker") && platform.isAndroid();
                var onBox = FxTestToolkit.runAndWait(() -> sceneCenter(field ? control.lookup(".arrow-button") : control));
                // puts the pointer where an earlier touch left it, since the stock ComboBox depends on the enter event
                // (JDK-8118434)
                FxTestToolkit.runAndWait(() -> glass(scene, MouseEvent.MOUSE_MOVED, new Point2D(300, 500)));
                for (String step : List.of("opens", "closes", "opens again", "closes again")) {
                    touch(scene, platform.isIos(), onBox, onBox);
                    FxTestToolkit.waitForEvents();
                    assertEquals(step.startsWith("opens"), FxTestToolkit.runAndWait(() -> isShowing(control)), platform + " " + kind + ": a tap on the box " + step);
                }
            }
        }
    }

    // UIMenu opens at the press and takes over that finger. The page does not scroll, and a lift beside the menu leaves
    // it open. The rows of the stock window do not follow the finger, but those of a menu in the scene do
    // (SceneMenuTest).
    @FxTest
    public void iosMenuTakesTheFingerThatOpenedIt() throws Exception {
        for (String kind : List.of("MenuButton", "SplitMenuButton")) {
            var fired = new ArrayList<String>();
            var button = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.IOS);
                var created = (MenuButton) dropDown(kind);
                created.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
                return created;
            });
            var page = FxTestToolkit.runAndWait(() -> page(button));
            var scene = FxTestToolkit.showScene(() -> new Scene(page), 393, 600);
            FxTestToolkit.waitForEvents();
            assertEquals(TouchMenuButtonSkin.class, FxTestToolkit.runAndWait(button::getSkin).getClass(), kind);
            var onButton = FxTestToolkit.runAndWait(() -> sceneCenter(kind.equals("MenuButton") ? button : button.lookup(".arrow-button")));

            FxTestToolkit.runAndWait(() -> {
                glass(scene, MouseEvent.MOUSE_ENTERED, onButton);
                FakeTouch.press(scene, onButton.getX(), onButton.getY());
                assertTrue(button.isShowing(), kind + ": open at the press");
            });
            FxTestToolkit.waitForEvents();

            FxTestToolkit.runAndWait(() -> {
                var beside = onButton.add(0, -DRAG);
                slide(scene, onButton, beside);
                FakeTouch.release(scene, beside.getX(), beside.getY());
                assertEquals(0, page.getVvalue(), kind + ": the page under the menu");
                assertTrue(button.isShowing(), kind + ": open after a lift beside the menu");
                assertEquals(List.of(), fired, kind);
                assertFalse(button.isArmed(), kind);
                button.hide();
            });
            FxTestToolkit.waitForEvents();

            FxTestToolkit.runAndWait(() -> {
                FakeTouch.press(scene, onButton.getX(), onButton.getY());
                FakeTouch.release(scene, onButton.getX(), onButton.getY());
                assertTrue(button.isShowing(), kind + ": open after a tap");
                assertEquals(List.of(), fired, kind);
            });
            hidePopups();
        }
    }

    // UIMenu of iOS 27 has 42 pt rows with no line between them, and 10 pt above the first and below the last row. The
    // menu of Material has 48 dp rows and 8 dp. This applies to the menus and to the list of a ComboBox.
    @FxTest
    public void menuRowsAndPaddingFollowThePlatform() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            double rowHeight = platform.isIos() ? 42 : 48;
            double padding = platform.isIos() ? 10 : 8;
            for (String kind : List.of("ChoiceBox", "ComboBox", "MenuButton")) {
                var control = FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    return dropDown(kind);
                });
                FxTestToolkit.showScene(() -> new Scene(new VBox(control)), 393, 600);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> show(control));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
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
                        // list cells in AtlantaFX have a transparent px below them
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

    // As with a click on an Android View, the button is pressed while held and opens its menu when the finger lifts on
    // it. The menu stays closed if the finger slid off the button or scrolled the page.
    @FxTest
    public void androidMenuOpensAtTheLift() throws Exception {
        for (String kind : List.of("MenuButton", "SplitMenuButton")) {
            var button = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                return (MenuButton) dropDown(kind);
            });
            var page = FxTestToolkit.runAndWait(() -> page(button));
            var scene = FxTestToolkit.showScene(() -> new Scene(page), 393, 600);
            FxTestToolkit.waitForEvents();
            var onButton = FxTestToolkit.runAndWait(() -> sceneCenter(kind.equals("MenuButton") ? button : button.lookup(".arrow-button")));
            FxTestToolkit.runAndWait(() -> {
                glass(scene, MouseEvent.MOUSE_MOVED, onButton);
                FakeTouch.press(scene, onButton.getX(), onButton.getY());
                assertFalse(button.isShowing(), kind + ": closed while held");
                assertTrue(button.isArmed(), kind + ": pressed while held");
                FakeTouch.release(scene, onButton.getX(), onButton.getY());
                assertTrue(button.isShowing(), kind + ": open at the lift");
                assertFalse(button.isArmed(), kind);
                button.hide();

                var beside = onButton.add(200, 0);
                FakeTouch.press(scene, onButton.getX(), onButton.getY());
                slide(scene, onButton, beside);
                assertFalse(button.isArmed(), kind + ": let go beside the button");
                slide(scene, beside, onButton);
                FakeTouch.release(scene, onButton.getX(), onButton.getY());
                assertFalse(button.isShowing(), kind + ": closed after sliding off the button");

                FakeTouch.press(scene, onButton.getX(), onButton.getY());
                slide(scene, onButton, onButton.add(0, -DRAG));
            });
            // held still, so no fling outlives the test
            FxTestToolkit.advance(Duration.millis(150));
            FxTestToolkit.runAndWait(() -> {
                FakeTouch.moveTo(scene, onButton.getX(), onButton.getY() - DRAG);
                FakeTouch.release(scene, onButton.getX(), onButton.getY() - DRAG);
                assertTrue(page.getVvalue() > 0, kind + ": the page scrolled");
                assertFalse(button.isShowing(), kind + ": closed after a scroll");
                assertFalse(button.isArmed(), kind);
            });
        }
    }

    // a page that scrolls, with enough room above the control to drag up from it
    private static ScrollPane page(Control control) {
        var above = new Region();
        above.setMinHeight(150);
        var below = new Region();
        below.setMinHeight(1200);
        return new ScrollPane(new VBox(above, control, below));
    }

    // a finger that is down, in steps of 10 px
    private static void slide(Scene scene, Point2D from, Point2D to) {
        int steps = (int) Math.ceil(from.distance(to) / 10);
        for (int i = 1; i <= steps; i++) {
            var at = from.add(to.subtract(from).multiply(i / (double) steps));
            FakeTouch.moveTo(scene, at.getX(), at.getY());
        }
    }

    // the stock behavior opens a closed menu at any release on the box
    @FxTest
    public void choiceBoxClosedUnderTheFingerStaysClosed() throws Exception {
        var choice = choiceBox();
        FxTestToolkit.showScene(() -> new Scene(new VBox(choice)), 393, 600);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(choice::show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var center = sceneCenter(choice);
            fire(choice, MouseEvent.MOUSE_PRESSED, center, 0);
            choice.hide();
            fire(choice, MouseEvent.MOUSE_RELEASED, center, 0);
            assertFalse(choice.isShowing(), "closed between the press and the lift");
            tapOn(choice);
            assertTrue(choice.isShowing(), "the next tap opens it");
        });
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

    // A finger that moves through the scene in steps of 10 px, with the pointer events that Glass sends. On Android the
    // pointer moves to the press and stays there after the lift, and it only enters the window at the first touch in
    // it. On iOS the pointer enters the window at the press and exits it after the lift.
    private static void touch(Scene scene, boolean ios, Point2D from, Point2D to) {
        FxTestToolkit.runAndWait(() -> {
            glass(scene, ios ? MouseEvent.MOUSE_ENTERED : MouseEvent.MOUSE_MOVED, from);
            FakeTouch.press(scene, from.getX(), from.getY());
            int steps = (int) Math.ceil(from.distance(to) / 10);
            for (int i = 1; i <= steps; i++) {
                var at = from.add(to.subtract(from).multiply(i / (double) steps));
                FakeTouch.moveTo(scene, at.getX(), at.getY());
            }
            FakeTouch.release(scene, to.getX(), to.getY());
            if (ios) {
                glass(scene, MouseEvent.MOUSE_EXITED, to);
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

    private static Point2D sceneCenter(Node node) {
        return node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
    }

    @FxTest
    public void datePickerOpensWithoutTheKeyboard() throws Exception {
        var date = FxTestToolkit.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
        var other = FxTestToolkit.runAndWait(() -> new Button("Other"));
        var scene = FxTestToolkit.showScene(() -> new Scene(new VBox(other, date)), 393, 600);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            other.requestFocus();
            var arrow = date.lookup(".arrow-button");
            arrow.fireEvent(tap(MouseEvent.MOUSE_PRESSED, arrow));
            arrow.fireEvent(tap(MouseEvent.MOUSE_RELEASED, arrow));
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(date.isShowing());
            assertFalse(date.getEditor().isFocused(), "the editor, which would raise the keyboard");
            assertSame(other, scene.getFocusOwner());
        });
        hidePopups();
    }

    @FxTest
    public void editableComboBoxOpensWithoutTheKeyboard() throws Exception {
        var combo = FxTestToolkit.runAndWait(() -> {
            var created = new ComboBox<String>();
            created.getItems().addAll("Apple", "Banana", "Cherry");
            created.setEditable(true);
            return created;
        });
        var fixed = FxTestToolkit.runAndWait(() -> new ComboBox<String>());
        var other = FxTestToolkit.runAndWait(() -> new Button("Other"));
        var scene = FxTestToolkit.showScene(() -> new Scene(new VBox(other, combo, fixed)), 393, 600);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(fixed.isFocusTraversable(), "a ComboBox without an editor");
            other.requestFocus();
            var arrow = combo.lookup(".arrow-button");
            arrow.fireEvent(tap(MouseEvent.MOUSE_PRESSED, arrow));
            arrow.fireEvent(tap(MouseEvent.MOUSE_RELEASED, arrow));
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(combo.isShowing());
            assertFalse(combo.getEditor().isFocused(), "the editor, which would raise the keyboard");
            assertSame(other, scene.getFocusOwner());
        });
        hidePopups();
        FxTestToolkit.runAndWait(() -> {
            var editor = combo.getEditor();
            editor.fireEvent(tap(MouseEvent.MOUSE_PRESSED, editor));
            editor.fireEvent(tap(MouseEvent.MOUSE_RELEASED, editor));
            assertTrue(editor.isFocused(), "a tap on the text types");
        });
    }

    // setText of the editor leaves the caret before the text
    @FxTest
    public void editableComboBoxPickLeavesTheCaretAtTheEnd() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = comboBox(platform);
            FxTestToolkit.runAndWait(() -> {
                combo.setEditable(true);
                combo.show();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                tapOn(cell(popupList(combo), 5));
                assertEquals("Item 5", combo.getEditor().getText(), platform.name());
                assertEquals(6, combo.getEditor().getCaretPosition(), platform + " behind the picked text");
                assertEquals(0, combo.getEditor().getSelection().getLength(), platform.name());
            });
            hidePopups();
        }
    }

    @FxTest
    public void datePickerAsksForTheKeysOfADate() throws Exception {
        var date = FxTestToolkit.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
        FxTestToolkit.showScene(() -> new Scene(new VBox(date)), 393, 600);
        FxTestToolkit.waitForEvents();
        assertEquals(InputTraits.KeyboardType.DATE, FxTestToolkit.runAndWait(() -> InputTraits.getKeyboardType(date)));
    }

    @FxTest
    public void datePickerShowsACalendarThatAPickCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var date = FxTestToolkit.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
            FxTestToolkit.showScene(() -> new Scene(new VBox(date)), 393, 600);
            FxTestToolkit.waitForEvents();
            assertInstanceOf(CalendarDatePickerSkin.class, FxTestToolkit.runAndWait(date::getSkin), platform.name());
            FxTestToolkit.runAndWait(date::show);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void datePickerWithDayCellsKeepsTheStockCalendar() throws Exception {
        var date = FxTestToolkit.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
        FxTestToolkit.runAndWait(() -> date.setDayCellFactory(picker -> new DateCell()));
        FxTestToolkit.showScene(() -> new Scene(new VBox(date)), 393, 600);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(date::show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var root = showingPopup().getScene().getRoot();
            assertNull(root.lookup(".calendar-view"));
            assertNotNull(root.lookup(".date-picker-popup"));
        });
    }

    private static ChoiceBox<String> choiceBox() {
        return FxTestToolkit.runAndWait(() -> {
            var choice = new ChoiceBox<String>();
            choice.getItems().addAll("One", "Two", "Three", "Four");
            choice.getSelectionModel().select(1);
            return choice;
        });
    }

    // longer than its ten visible rows, the third one selected
    private static ComboBox<String> comboBox(MobileOs platform) throws Exception {
        var combo = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            var created = new ComboBox<String>();
            created.getItems().addAll(IntStream.range(0, 30).mapToObj(i -> "Item " + i).toList());
            created.getSelectionModel().select(2);
            return created;
        });
        FxTestToolkit.showScene(() -> new Scene(new VBox(combo)), 393, 600);
        FxTestToolkit.waitForEvents();
        assertInstanceOf(ScrollingComboBoxSkin.class, FxTestToolkit.runAndWait(combo::getSkin), platform.name());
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

    // a tap that moves a little within the slop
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

    // the background of the row or part, transparent without one
    private static Paint fill(Node node) {
        node.applyCss();
        var background = ((Region) node).getBackground();
        return background == null || background.getFills().isEmpty() ? Color.TRANSPARENT : background.getFills().get(0).getFill();
    }

    // the capsule of a UIButton on the screen as the iOS theme draws it, 5 pt inside the top and the bottom of the
    // control: 34 pt in the 44 pt touch target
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

    // Also sends the click that follows a real press and release. The popup hides on it unless it is consumed.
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
