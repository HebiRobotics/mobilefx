package us.hebi.mobile.ui.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.application.Application;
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
import javafx.util.StringConverter;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The stock popup windows that the controls open without a {@link MobileRoot}, as an installed theme shows them:
 * a MenuButton's menu that opens at the press on iOS and at the lift on Android, the box as wide as
 * -mobile-width says, the list on its selected item, no CSS warnings inside the popups, a DatePicker's
 * CalendarView that a pick closes and that opens without the keyboard as an editable ComboBox's list does, the
 * finger's row lit in a list, and a finger that scrolls a list picks nothing. Where the windows open, how they
 * move and what a touch beside them does is JavaFX's.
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

    @TestFx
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

    @TestFx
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

    @TestFx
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

    @TestFx
    public void boxWidthFollowsThePlatform() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean combo : new boolean[]{true, false}) {
                var what = platform + (combo ? " ComboBox" : " ChoiceBox");
                double[] selected = boxWidths(platform, combo, false, "-mobile-width: selected");
                double[] widest = boxWidths(platform, combo, false, "-mobile-width: widest");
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
                // the theme's own, which the app's style above overrides on either platform
                assertArrayEquals(platform == MobileOs.IOS ? selected : widest, boxWidths(platform, combo, false, null), 1E-6, what + " by its theme");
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

    // UIDatePicker's compact style on iOS: no text entry and no arrow, as wide as the date. Android's docked picker
    // keeps its outlined text field.
    @TestFx
    public void datePickerFollowsThePlatform() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var date = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                return new DatePicker(LocalDate.of(2026, 5, 4));
            });
            FxPlatform.showScene(() -> new Scene(new VBox(date)), 393, 600);
            FxPlatform.waitForEvents();
            double shortDate = FxPlatform.runAndWait(date::getWidth);
            FxPlatform.runAndWait(() -> date.setValue(LocalDate.of(2026, 12, 31)));
            FxPlatform.waitForEvents();
            double longDate = FxPlatform.runAndWait(date::getWidth);
            double arrow = FxPlatform.runAndWait(() -> ((Region) date.lookup(".arrow-button")).getWidth());
            if (platform == MobileOs.IOS) {
                assertFalse(date.isEditable(), "iOS takes no text");
                assertEquals(0, arrow, 1E-6, "iOS has no arrow");
                assertTrue(shortDate < longDate, "iOS as wide as its date: " + shortDate + " for May 4, " + longDate + " for Dec 31");
                assertTrue(longDate < 200, "iOS no wider than its date: " + longDate);
            } else {
                assertTrue(date.isEditable(), "Android types the date");
                assertTrue(arrow > 0, "Android has its button");
                assertEquals(shortDate, longDate, 1E-6, "Android keeps its width");
                assertEquals(56, FxPlatform.runAndWait(date::getHeight), 1E-6, "Android's outlined field");
            }
        }
        // the app's own choice stays, and a DatePicker is editable again under another skin
        var pickers = FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            var readOnly = new DatePicker(LocalDate.of(2026, 5, 4));
            readOnly.setEditable(false);
            return List.of(readOnly, new DatePicker(LocalDate.of(2026, 5, 4)));
        });
        FxPlatform.showScene(() -> new Scene(new VBox(pickers.get(0), pickers.get(1))), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertFalse(pickers.get(1).isEditable());
            pickers.forEach(picker -> picker.setSkin(new DatePickerSkin(picker)));
            assertFalse(pickers.get(0).isEditable(), "the app's");
            assertTrue(pickers.get(1).isEditable(), "the skin's");
        });
    }

    // UIDatePicker's compact style shows the medium date, Android's field the short one
    @TestFx
    public void datePickerTextFollowsThePlatform() throws Exception {
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.Category.FORMAT, Locale.US);
        try {
            var date = LocalDate.of(2026, 10, 11);
            var pickers = FxPlatform.runAndWait(() -> {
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
                return List.of(ios, own, new DatePicker(date));
            });
            FxPlatform.showScene(() -> new Scene(new VBox(pickers.get(0), pickers.get(1), pickers.get(2))), 393, 600);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                // the platform of the theme when the skin is made
                MobileTheme.setPlatform(MobileOs.IOS);
                pickers.get(0).setSkin(new CalendarDatePickerSkin(pickers.get(0)));
                pickers.get(1).setSkin(new CalendarDatePickerSkin(pickers.get(1)));
                assertEquals("Oct 11, 2026", pickers.get(0).getEditor().getText());
                assertEquals("own 2026-10-11", pickers.get(1).getEditor().getText(), "the app's converter");
                assertEquals("10/11/2026", pickers.get(2).getEditor().getText(), "Android");
                pickers.get(0).setSkin(new DatePickerSkin(pickers.get(0)));
                assertEquals("10/11/2026", pickers.get(0).getEditor().getText(), "the stock skin's");
            });
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, locale);
        }
    }

    // UIDatePicker's compact text in English / Austria is iOS's own medium date, "14.10.2026", where the JDK's CLDR
    // has "14 Oct 2026"
    @TestFx
    public void datePickerTextFromTheSystem() {
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("en-AT"));
        try {
            var date = LocalDate.of(2026, 10, 14);
            FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.IOS);
                var picker = new DatePicker(date);
                picker.setSkin(new CalendarDatePickerSkin(picker));
                assertEquals("14 Oct 2026", picker.getEditor().getText(), "the JDK's");
                // the stock skin in between brings the stock converter back, which the next skin replaces
                picker.setSkin(new DatePickerSkin(picker));
                MobileTheme.setSystemDateTimePatterns((dateStyle, timeStyle) -> dateStyle == FormatStyle.MEDIUM ? "dd.MM.y" : null);
                picker.setSkin(new CalendarDatePickerSkin(picker));
                assertEquals("14.10.2026", picker.getEditor().getText());
                assertEquals(LocalDate.of(2026, 3, 1), picker.getConverter().fromString("01.03.2026"));
                picker.setSkin(new DatePickerSkin(picker));
                MobileTheme.setSystemDateTimePatterns((dateStyle, timeStyle) -> "dd.MM.y b");
                picker.setSkin(new CalendarDatePickerSkin(picker));
                assertEquals("14 Oct 2026", picker.getEditor().getText(), "the JDK's for a letter java.time does not know");
            });
        } finally {
            MobileTheme.setSystemDateTimePatterns(null);
            Locale.setDefault(Locale.Category.FORMAT, locale);
        }
    }

    @TestFx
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

    @TestFx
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
    @TestFx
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

    @TestFx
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

    @TestFx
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

    @TestFx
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

    // a screen reader's double tap on a row selects it and fires the list, as the reader bridge's AccessibleTree does
    @TestFx
    public void comboBoxReaderChoiceCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean editable : new boolean[]{false, true}) {
                var combo = comboBox(platform);
                FxPlatform.runAndWait(() -> {
                    combo.setEditable(editable);
                    combo.show();
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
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

    @TestFx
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

    // The list and the calendar have no owner node, so a press on their own box hides them like one beside it
    @TestFx
    public void tapOnTheBoxOfAnOpenPopupCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String kind : List.of("MenuButton", "DatePicker", "ChoiceBox", "ComboBox")) {
                var control = FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    return dropDown(kind);
                });
                var scene = FxPlatform.showScene(() -> new Scene(new VBox(control)), 393, 600);
                FxPlatform.waitForEvents();
                // Android's text field types the date, its button opens the calendar. iOS's compact date has no button.
                boolean field = kind.equals("DatePicker") && platform == MobileOs.ANDROID;
                var onBox = FxPlatform.runAndWait(() -> sceneCenter(field ? control.lookup(".arrow-button") : control));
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

    // UIMenu opens at the press and takes that finger: the page stays and a lift beside the menu leaves it open.
    // The rows of the stock window do not follow that finger, those of a menu in the scene do (SceneMenuTest).
    @TestFx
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
                var beside = onButton.add(0, -DRAG);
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

    // UIMenu of iOS 27 has 42 pt rows with no line between them and 10 pt above the first and below the last,
    // Material's menu 48 dp rows in 8 dp, in the menus and in a ComboBox's list alike
    @TestFx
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

    // a finger that is down, in steps of 10 px
    private static void slide(Scene scene, Point2D from, Point2D to) {
        int steps = (int) Math.ceil(from.distance(to) / 10);
        for (int i = 1; i <= steps; i++) {
            glass(scene, MouseEvent.MOUSE_DRAGGED, from.add(to.subtract(from).multiply(i / (double) steps)));
        }
    }

    // the stock behavior opens a closed menu at any release on the box
    @TestFx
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

    @TestFx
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

    @TestFx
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
    @TestFx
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

    @TestFx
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

    @TestFx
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

    @TestFx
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

    private static ChoiceBox<String> choiceBox() {
        return FxPlatform.runAndWait(() -> {
            var choice = new ChoiceBox<String>();
            choice.getItems().addAll("One", "Two", "Three", "Four");
            choice.getSelectionModel().select(1);
            return choice;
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
