package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.BottomSheet.Detent;
import us.hebi.mobilefx.controls.BottomSheet.Sizing;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A BottomSheet that shows as a form or page sheet in the window of an iPad, like in UIKit. The tests cover the frame for
 * each window size and detents, a window that changes while the sheet shows, the keyboard, the drag that dismisses a
 * centered sheet, and the corners and scroll bars.
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
public class SheetFormTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // the frames of the iPad Pro 11" in both orientations, and the same rules in a small window
    @FxTest
    public void formPerWindowSize() {
        FxTestToolkit.runAndWait(() -> {
            check(1210, 834, 200, new double[]{315, 317, 580, 200}, CENTERED, Detent.CONTENT);
            check(1210, 834, 2000, new double[]{315, 87, 580, 660}, CENTERED, Detent.CONTENT);
            check(1210, 834, 200, new double[]{315, 87, 580, 660}, CENTERED, Detent.LARGE);
            check(1210, 834, 200, new double[]{315, 376, 580, 438}, BOTTOM, Detent.MEDIUM, Detent.LARGE);
            check(1210, 834, 200, new double[]{315, 514, 580, 300}, BOTTOM, Detent.height(300), Detent.LARGE);
            check(834, 1210, 200, new double[]{127, 505, 580, 200}, CENTERED, Detent.CONTENT);
            check(834, 1210, 200, new double[]{127, 275, 580, 660}, CENTERED, Detent.LARGE);
            check(834, 1210, 200, new double[]{127, 541.5, 580, 648.5}, BOTTOM, Detent.MEDIUM, Detent.LARGE);
            check(700, 600, 200, new double[]{60, 200, 580, 200}, CENTERED, Detent.CONTENT);
            check(700, 600, 200, new double[]{60, 32, 580, 536}, CENTERED, Detent.LARGE);
            check(700, 600, 200, new double[]{60, 273, 580, 307}, BOTTOM, Detent.MEDIUM, Detent.LARGE);
        });
    }

    // as wide as the window in portrait and in a small window, except for a sheet that is as tall as its content
    @FxTest
    public void pagePerWindowSize() {
        FxTestToolkit.runAndWait(() -> {
            checkPage(1210, 834, 200, new double[]{137, 317, 936, 200}, CENTERED, Detent.CONTENT);
            checkPage(1210, 834, 2000, new double[]{137, 32, 936, 770}, CENTERED, Detent.CONTENT);
            checkPage(1210, 834, 200, new double[]{137, 32, 936, 770}, CENTERED, Detent.LARGE);
            checkPage(1210, 834, 200, new double[]{137, 376, 936, 438}, BOTTOM, Detent.MEDIUM, Detent.LARGE);
            checkPage(834, 1210, 200, new double[]{32, 505, 770, 200}, CENTERED, Detent.CONTENT);
            checkPage(834, 1210, 200, new double[]{0, 32, 834, 1178}, NO_CARD, Detent.LARGE);
            checkPage(834, 1210, 200, new double[]{8, 546.33, 818, 655.67}, BOTTOM, Detent.MEDIUM, Detent.LARGE);
            checkPage(700, 600, 200, new double[]{32, 200, 636, 200}, CENTERED, Detent.CONTENT);
            checkPage(700, 600, 200, new double[]{0, 32, 700, 568}, NO_CARD, Detent.LARGE);
            checkPage(700, 600, 200, new double[]{8, 278.4, 684, 313.6}, BOTTOM, Detent.MEDIUM, Detent.LARGE);
        });
    }

    @FxTest
    public void phonesIgnoreTheSizing() {
        FxTestToolkit.runAndWait(() -> {
            checkPage(852, 393, 200, new double[]{126, 193, 600, 200}, NO_CARD, Detent.CONTENT);
            checkPage(852, 393, 200, new double[]{0, 0, 852, 393}, NO_CARD, Detent.LARGE);
            checkPage(852, 393, 200, new double[]{0, 0, 852, 393}, NO_CARD, Detent.MEDIUM, Detent.LARGE);
            checkPage(393, 852, 200, new double[]{8, 644, 377, 200}, CARD, Detent.CONTENT);
            checkPage(393, 852, 200, new double[]{0, 24, 393, 828}, NO_CARD, Detent.LARGE);
            checkPage(393, 852, 200, new double[]{8, 403.7, 377, 440.3}, CARD, Detent.MEDIUM, Detent.LARGE);
        });
    }

    @FxTest
    public void sizingChangedWhileItShows() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(1210, 834);
            var bottomSheet = sheet(200, Detent.LARGE);
            bottomSheet.show(shell);
            waitForIdleAndLayOut(shell);
            bottomSheet.setSizing(Sizing.PAGE);
            FxTestToolkit.runLayoutPulse(shell.getScene());
            assertFrame(new double[]{137, 32, 936, 770}, card(shell), "a page");
            bottomSheet.setSizing(Sizing.FORM);
            FxTestToolkit.runLayoutPulse(shell.getScene());
            assertFrame(new double[]{315, 87, 580, 660}, card(shell), "a form");
        });
    }

    // a phone in landscape shows a sheet with large() on the whole screen and a short one at the bottom
    @FxTest
    public void compactHeight() {
        FxTestToolkit.runAndWait(() -> {
            check(852, 393, 200, new double[]{126, 193, 600, 200}, NO_CARD, Detent.CONTENT);
            check(852, 393, 200, new double[]{0, 0, 852, 393}, NO_CARD, Detent.LARGE);
            check(852, 393, 200, new double[]{0, 0, 852, 393}, NO_CARD, Detent.MEDIUM, Detent.LARGE);
        });
    }

    @FxTest
    public void compactWidthAsOnAnIphone() {
        FxTestToolkit.runAndWait(() -> {
            check(393, 852, 200, new double[]{8, 644, 377, 200}, CARD, Detent.CONTENT);
            check(393, 852, 200, new double[]{0, 24, 393, 828}, NO_CARD, Detent.LARGE);
            check(393, 852, 200, new double[]{8, 403.7, 377, 440.3}, CARD, Detent.MEDIUM, Detent.LARGE);
        });
    }

    @FxTest
    public void largeReachesUpFromTheGap() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(1210, 834);
            var bottomSheet = sheet(200, Detent.MEDIUM, Detent.LARGE);
            bottomSheet.show(shell);
            waitForIdleAndLayOut(shell);
            bottomSheet.setSelectedDetent(Detent.LARGE);
            waitForIdleAndLayOut(shell);
            assertFrame(new double[]{315, 32, 580, 782}, card(shell), "at large");
        });
    }

    // the sheet changes to another form with the same content, and back
    @FxTest
    public void followsTheWindow() {
        for (var detents : new Detent[][]{{Detent.CONTENT}, {Detent.LARGE}, {Detent.MEDIUM, Detent.LARGE}}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(1210, 834);
                var bottomSheet = sheet(200, detents);
                bottomSheet.show(shell);
                waitForIdleAndLayOut(shell);
                var wide = card(shell);
                var padding = bottomSheet.getPadding();

                resize(shell, 393, 852);
                var phone = shell(393, 852);
                var other = sheet(200, detents);
                other.show(phone);
                waitForIdleAndLayOut(phone);
                assertEquals(card(phone), card(shell), detents[0] + " as one shown there");
                assertEquals(other.getPadding(), bottomSheet.getPadding(), detents[0] + " above the home indicator");
                assertTrue(bottomSheet.isShowing());

                resize(shell, 1210, 834);
                assertEquals(wide, card(shell), detents[0] + " back");
                assertEquals(padding, bottomSheet.getPadding(), detents[0] + " back");
            });
        }
    }

    // The card moves up until the bottom clears the keyboard or the top is at 42. The rest of the content scrolls.
    @FxTest
    public void centeredCardAboveTheKeyboard() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(1210, 834);
            sheet(200, Detent.CONTENT).show(shell);
            waitForIdleAndLayOut(shell);
            setKeyboardOverlap(shell, 300);
            assertFrame(new double[]{315, 317, 580, 200}, card(shell), "in place, clear of the keyboard");
            setKeyboardOverlap(shell, 428);
            assertFrame(new double[]{315, 206, 580, 200}, card(shell), "on the keyboard");
            setKeyboardOverlap(shell, 0);
            assertFrame(new double[]{315, 317, 580, 200}, card(shell), "back");

            var tall = shell(1210, 834);
            var bottomSheet = sheet(620, Detent.LARGE);
            bottomSheet.show(tall);
            waitForIdleAndLayOut(tall);
            setKeyboardOverlap(tall, 428);
            var card = card(tall);
            assertEquals(42, card.getMinY(), 0.5, "its top");
            assertEquals(834 - 428, card.getMaxY(), 0.5, "its bottom at the keyboard");
            scroll(tall).setVvalue(1);
            FxTestToolkit.runLayoutPulse(tall.getScene());
            var last = Nodes.getSceneBounds(bottomSheet.getChildren().getLast());
            assertEquals(834 - 428 - bottomSheet.snappedBottomInset(), last.getMaxY(), 0.5, "scrolled to its end");
        });
    }

    // Released at rest. The sheet closes after more than half of the way off the screen (measured on the iPad: 364 returns,
    // 387.5 dismisses).
    @FxTest
    public void slowDragOfACenteredCard() {
        FxTestToolkit.runAndWait(() -> {
            for (double pixels : new double[]{364, 387.5}) {
                var shell = shell(1210, 834);
                var bottomSheet = sheet(200, Detent.LARGE);
                bottomSheet.show(shell);
                waitForIdleAndLayOut(shell);
                var scroll = scroll(shell);
                var nanos = new long[]{1};
                ((FingerScroller) scroll.getProperties().get(Scrolling.class)).nanoTime = () -> nanos[0];
                fire(scroll, MouseEvent.MOUSE_PRESSED, 100);
                // past the touch slop first
                double y = 110;
                fire(scroll, MouseEvent.MOUSE_DRAGGED, y);
                for (double left = pixels; left > 0; left -= 10) {
                    nanos[0] += 16_000_000;
                    y += Math.min(10, left);
                    fire(scroll, MouseEvent.MOUSE_DRAGGED, y);
                }
                FxTestToolkit.runLayoutPulse(shell.getScene());
                assertFrame(new double[]{315, 87 + pixels, 580, 660}, card(shell), "under the finger");
                nanos[0] += 500_000_000;
                fire(scroll, MouseEvent.MOUSE_RELEASED, y);
                assertEquals(pixels < 373.5, bottomSheet.isShowing(), pixels + " px");
                if (bottomSheet.isShowing()) {
                    waitForIdleAndLayOut(shell);
                    assertFrame(new double[]{315, 87, 580, 660}, card(shell), "back");
                }
            }
        });
    }

    // in UIKit the content scrolls behind the handle, and in Compose it ends below the handle
    @FxTest
    public void cornersAndHandleStayWhileTheContentScrolls() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (double[] size : new double[][]{{393, 852}, {1210, 834}}) {
                    String at = platform + " " + size[0] + " x " + size[1];
                    var shell = shell(platform, size[0], size[1]);
                    var bottomSheet = sheet(1500, Detent.MEDIUM, Detent.LARGE);
                    bottomSheet.show(shell);
                    bottomSheet.setSelectedDetent(Detent.LARGE);
                    waitForIdleAndLayOut(shell);
                    var grab = scroll(shell).lookup(".grab");
                    var before = Nodes.getSceneBounds(grab);
                    scroll(shell).setVvalue(1);
                    FxTestToolkit.runLayoutPulse(shell.getScene());
                    assertTrue(Scrolling.getVerticalOffset(scroll(shell)) > 0, at + " scrolls");
                    assertEquals(before, Nodes.getSceneBounds(grab), at + " handle");
                    assertTrue(cornerRadius(shell) > 0, at + " corners");
                }
            }
        });
    }

    // Only the content goes past the end. It follows the finger on iOS, and stretches on Android.
    @FxTest
    public void staysInPlaceWhileTheContentIsPulledPastItsEnd() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (double[] size : new double[][]{{393, 852}, {1210, 834}}) {
                FxTestToolkit.runAndWait(() -> {
                    String at = platform + " " + size[0] + " x " + size[1];
                    var shell = shell(platform, size[0], size[1]);
                    MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                    var label = new Label("Last");
                    var bottomSheet = sheet(1500, Detent.LARGE).add(label).setFooter(new Button("Done"));
                    bottomSheet.show(shell);
                    FxTestToolkit.runLayoutPulse(shell.getScene());
                    FxTestToolkit.advance(Duration.seconds(2));
                    var scroll = scroll(shell);
                    scroll.setVvalue(1);
                    FxTestToolkit.runLayoutPulse(shell.getScene());
                    var before = getPartBounds(scroll);
                    double last = Nodes.getSceneBounds(label).getMinY();
                    double x = size[0] / 2;
                    FakeTouch.press(shell.getScene(), x, 500);
                    for (double y = 490; y >= 200; y -= 10) {
                        FakeTouch.moveTo(shell.getScene(), x, y);
                    }
                    FxTestToolkit.runLayoutPulse(shell.getScene());
                    assertNotEquals(last, Nodes.getSceneBounds(label).getMinY(), 0.5, at + " the content moves");
                    assertEquals(before, getPartBounds(scroll), at);
                    FakeTouch.release(shell.getScene(), x, 200);
                });
            }
        }
    }

    // each show uses another scroll pane
    @FxTest
    public void showsItsHandleAndFooterAgain() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var shell = shell(platform, 393, 852);
                var bottomSheet = sheet(1500, Detent.LARGE).setFooter(new Button("Done"));
                bottomSheet.show(shell);
                waitForIdleAndLayOut(shell);
                var first = scroll(shell);
                var before = getPartBounds(first);
                bottomSheet.hide();
                waitForIdleAndLayOut(shell);
                assertNull(scroll(shell), platform + " gone");
                bottomSheet.show(shell);
                waitForIdleAndLayOut(shell);
                assertNotSame(first, scroll(shell), platform.name());
                assertEquals(before, getPartBounds(scroll(shell)), platform + " again");

                bottomSheet.setFooter(new Button("One"), new Button("Two"));
                waitForIdleAndLayOut(shell);
                assertEquals(2, scroll(shell).lookupAll(".footer .button").size(), platform + " a new footer while it shows");
                bottomSheet.hide();
                waitForIdleAndLayOut(shell);

                var page = shell.getCurrentPage();
                for (int i = 0; i < 2; i++) {
                    page.setBottomSheet(bottomSheet);
                    waitForIdleAndLayOut(shell);
                    assertSame(scroll(shell), bottomSheet.getHandle().getParent(), platform + " docked");
                    assertSame(scroll(shell), bottomSheet.getFooter().getParent(), platform + " docked");
                    page.setBottomSheet(null);
                    waitForIdleAndLayOut(shell);
                }
            }
        });
    }

    private static List<Bounds> getPartBounds(ScrollPane scroll) {
        return Stream.of(".surface", ".grab", ".footer", ".footer .button").map(part -> Nodes.getSceneBounds(scroll.lookup(part))).toList();
    }

    // A plain row has no color in a sheet. The color of a page covered the corners and was black in ios dark. A row in a
    // SwipeRow has a color that hides the actions.
    @FxTest
    public void plainRowsShowTheSheet() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                FxTestToolkit.runAndWait(() -> {
                    var shell = shell(platform, 393, 852);
                    shell.getScene().getPreferences().setColorScheme(scheme);
                    var row = new ListItem("Row");
                    var swiped = new ListItem("Swiped");
                    new BottomSheet("Sheet").add(new VBox(row, new SwipeRow(swiped))).show(shell);
                    waitForIdleAndLayOut(shell);
                    assertEquals(0, fill(row).getOpacity(), platform + " " + scheme);
                    assertEquals(fill((Region) scroll(shell).lookup(".surface")), fill(swiped), platform + " " + scheme);
                });
            }
        }
    }

    // The same for the rows of a ListView and for an EmptyState. A lifted row hides the rows under it.
    @FxTest
    public void listViewAndEmptyStateShowTheSheet() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                FxTestToolkit.runAndWait(() -> {
                    var shell = shell(platform, 393, 852);
                    shell.getScene().getPreferences().setColorScheme(scheme);
                    var list = new ListView<>(FXCollections.observableArrayList("One", "Two", "Three"));
                    list.setPrefHeight(200);
                    ListReorder.setReorderable(list, true);
                    var empty = new EmptyState(Icons.CHECK, "Empty", "Nothing here");
                    new BottomSheet("Sheet").add(new VBox(list, empty)).show(shell);
                    waitForIdleAndLayOut(shell);
                    assertEquals(0, fill((Region) list.lookup(".list-cell")).getOpacity(), platform + " " + scheme);
                    assertEquals(0, fill(empty).getOpacity(), platform + " " + scheme);

                    var grip = Nodes.getSceneBounds(list.lookup(".reorder-grip"));
                    FakeTouch.press(shell.getScene(), grip.getCenterX(), grip.getCenterY());
                    waitForIdleAndLayOut(shell);
                    assertEquals(fill((Region) scroll(shell).lookup(".surface")), fill((Region) list.lookup(".lifted")), platform + " " + scheme);
                    FakeTouch.release(shell.getScene(), grip.getCenterX(), grip.getCenterY());
                });
            }
        }
    }

    // at the top of a sheet and at the bottom of a card, also while the color fades out
    @FxTest
    public void pressedRowStaysInsideTheCorners() throws Exception {
        checkPress(MobileOs.IOS, 393, 852, true);
        checkPress(MobileOs.IOS, 393, 852, false);
        checkPress(MobileOs.IOS, 834, 980, true);
        checkPress(MobileOs.IOS, 834, 980, false);
        checkPress(MobileOs.ANDROID, 393, 852, false);
    }

    private static void checkPress(MobileOs platform, double width, double height, boolean bottom) throws Exception {
        String at = platform + " " + width + (bottom ? " bottom" : " top");
        // in a window, without one JavaFX runs no CSS transitions
        var scene = FxTestToolkit.showScene(() -> shell(platform, width, height).getScene(), width, height);
        FxTestToolkit.runAndWait(() -> {
            var shell = (Shell) ((MobileRoot) scene.getRoot()).getContent();
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                rows.getChildren().add(new ListItem("Row " + i));
            }
            new BottomSheet().add(rows).setDetents(Detent.MEDIUM, Detent.LARGE).show(shell);
            FxTestToolkit.waitForIdle(scene);
            scroll(shell).setVvalue(0.5);
            // the snapshots would show an old picture from the cache
            scroll(shell).lookup(".viewport").setCache(false);
            MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
            FxTestToolkit.waitForIdle(scene);

            var card = card(shell);
            // One point outside of the corner and one in the row. On Android it is beside the strip behind the handle.
            double y = bottom ? card.getMaxY() - 8 : card.getMinY() + 8;
            var corner = new Point2D(card.getMinX() + 3, y);
            var inside = new Point2D(card.getMinX() + (platform.isIos() ? 100 : 14), y);
            var row = (ListItem) rows.getChildren().stream().filter(node -> Nodes.getSceneBounds(node).contains(inside)).findFirst().orElseThrow();
            var before = colors(scene, corner, inside);
            row.pseudoClassStateChanged(Gestures.ACTIVE, true);
            FxTestToolkit.advance(Duration.millis(200));
            var pressed = colors(scene, corner, inside);
            assertEquals(before.get(0), pressed.get(0), at + " pressed");
            assertNotEquals(before.get(1), pressed.get(1), at + " pressed");
            row.pseudoClassStateChanged(Gestures.ACTIVE, false);
            FxTestToolkit.advance(Duration.millis(100));
            var fading = colors(scene, corner, inside);
            assertEquals(before.get(0), fading.get(0), at + " fading");
            assertNotEquals(before.get(1), fading.get(1), at + " fading");
            FxTestToolkit.waitForIdle(scene);
            assertEquals(before, colors(scene, corner, inside), at + " released");
        });
    }

    private static List<Color> colors(Scene scene, Point2D... points) {
        var pixels = scene.getRoot().snapshot(null, null).getPixelReader();
        return Stream.of(points).map(point -> pixels.getColor((int) point.getX(), (int) point.getY())).toList();
    }

    // The same for a TreeView and for a TableView with its column header, both without a frame. A selected row looks the
    // same as on a page.
    @FxTest
    public void treeAndTableShowTheSheet() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                FxTestToolkit.runAndWait(() -> {
                    String what = platform + " " + scheme;
                    var shell = shell(platform, 393, 852);
                    shell.getScene().getPreferences().setColorScheme(scheme);
                    var onPage = new VBox(tree(), table());
                    ((StackPane) shell.getCurrentPage().getContent()).getChildren().add(onPage);
                    var inSheet = new VBox(tree(), table());
                    new BottomSheet("Sheet").add(inSheet).show(shell);
                    waitForIdleAndLayOut(shell);
                    for (var row : List.of(".sheet > .tree-cell", ".sheet > .table-row-cell")) {
                        var pageRows = rows(onPage, row);
                        var sheetRows = rows(inSheet, row);
                        assertTrue(sheetRows.size() > 3, what + " with some below the last row");
                        for (int i = 0; i < sheetRows.size(); i++) {
                            String at = what + " " + row + " " + i;
                            assertEquals(pageRows.get(i).getHeight(), sheetRows.get(i).getHeight(), at);
                            if (i == 1) {
                                assertEquals(pageRows.get(i).getBackground(), sheetRows.get(i).getBackground(), at + " selected");
                            } else {
                                assertClear(sheetRows.get(i), at);
                            }
                        }
                    }
                    for (var control : inSheet.getChildren()) {
                        assertEquals(Insets.EMPTY, ((Region) control).getInsets(), what + " no frame");
                    }
                    assertClear((Region) inSheet.lookup(".column-header-background"), what);
                    var line = ((Region) inSheet.lookup(".sheet > .table-row-cell")).getBorder();
                    assertNotNull(line, what + " the line under a row");
                    assertEquals(((Region) onPage.lookup(".sheet > .table-row-cell")).getBackground().getFills().getFirst().getFill(),
                            line.getStrokes().getFirst().getBottomStroke(), what);
                });
            }
        }
    }

    private static TreeView<String> tree() {
        var root = new TreeItem<>("One");
        root.setExpanded(true);
        root.getChildren().addAll(List.of(new TreeItem<>("Two"), new TreeItem<>("Three")));
        var tree = new TreeView<>(root);
        tree.setPrefHeight(300);
        tree.getSelectionModel().select(1);
        return tree;
    }

    private static TableView<String> table() {
        var table = new TableView<>(FXCollections.observableArrayList("One", "Two", "Three"));
        var column = new TableColumn<String, String>("Name");
        column.setCellValueFactory(row -> new SimpleStringProperty(row.getValue()));
        table.getColumns().add(column);
        table.setPrefHeight(300);
        table.getSelectionModel().select(1);
        return table;
    }

    private static List<Region> rows(Region parent, String row) {
        return parent.lookupAll(row).stream().map(Region.class::cast)
                .sorted(Comparator.comparingDouble(node -> Nodes.getSceneBounds(node).getMinY())).toList();
    }

    private static void assertClear(Region region, String message) {
        if (region.getBackground() != null) {
            for (var fill : region.getBackground().getFills()) {
                assertEquals(0, ((Color) fill.getFill()).getOpacity(), message);
            }
        }
    }

    // after a change of the detent, a window that rotates or crosses 600 px, a custom radius of an app, and another theme
    @FxTest
    public void contentClipFollowsTheCorners() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(393, 852);
            var bottomSheet = sheet(1500, Detent.MEDIUM, Detent.LARGE);
            bottomSheet.show(shell);
            waitForIdleAndLayOut(shell);
            assertRoundClip(shell, "iPhone's card");
            bottomSheet.setSelectedDetent(Detent.LARGE);
            waitForIdleAndLayOut(shell);
            assertRoundClip(shell, "iPhone at large");
            resize(shell, 852, 393);
            waitForIdleAndLayOut(shell);
            assertPlainClip(scroll(shell), "full screen");
            resize(shell, 834, 1210);
            waitForIdleAndLayOut(shell);
            assertRoundClip(shell, "form sheet");
            resize(shell, 393, 852);
            waitForIdleAndLayOut(shell);
            assertRoundClip(shell, "iPhone in portrait");

            var surface = scroll(shell).lookup(".surface");
            surface.setStyle("-fx-background-radius: 5px 6px 7px 8px;");
            waitForIdleAndLayOut(shell);
            assertRoundClip(shell, "an app's radii");
            surface.setStyle("-fx-background-radius: 0;");
            waitForIdleAndLayOut(shell);
            assertPlainClip(scroll(shell), "without a radius");
            surface.setStyle(null);
            shell.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            waitForIdleAndLayOut(shell);
            assertRoundClip(shell, "Android's theme");

            var pane = new ScrollPane(new Region());
            ((StackPane) shell.getCurrentPage().getContent()).getChildren().add(pane);
            waitForIdleAndLayOut(shell);
            assertPlainClip(pane, "outside of a sheet");
        });
    }

    // the detent, the rotation, or the skin changes, or the sheet closes, while the content is pulled past an end
    @FxTest
    public void contentClipReturnsAfterAPull() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(393, 852);
            var bottomSheet = sheet(1500, Detent.MEDIUM, Detent.LARGE);
            bottomSheet.show(shell);
            waitForIdleAndLayOut(shell);
            pull(shell, -60);
            bottomSheet.setSelectedDetent(Detent.LARGE);
            waitForIdleAndLayOut(shell);
            pull(shell, 0);
            assertRoundClip(shell, "at large");
            assertNull(scroll(shell).getClip());

            pull(shell, 60);
            resize(shell, 852, 393);
            waitForIdleAndLayOut(shell);
            pull(shell, 0);
            assertPlainClip(scroll(shell), "full screen");
            assertNull(scroll(shell).getClip());

            pull(shell, 60);
            resize(shell, 393, 852);
            waitForIdleAndLayOut(shell);
            assertInstanceOf(Rectangle.class, scroll(shell).lookup(".viewport").getClip());
            scroll(shell).setSkin(new ScrollingScrollPaneSkin(scroll(shell)));
            waitForIdleAndLayOut(shell);
            assertRoundClip(shell, "a new skin");
            assertNull(scroll(shell).getClip());

            pull(shell, 60);
            bottomSheet.hide();
            waitForIdleAndLayOut(shell);
            bottomSheet.show(shell);
            waitForIdleAndLayOut(shell);
            assertRoundClip(shell, "shown again");
            assertNull(scroll(shell).getClip());
        });
    }

    private static void pull(Shell shell, double past) {
        FingerScroller.install(scroll(shell)).bounce.setValue(past);
        FxTestToolkit.runLayoutPulse(shell.getScene());
    }

    private static void assertRoundClip(Shell shell, String name) {
        var surface = (Region) scroll(shell).lookup(".surface");
        var radii = surface.getBackground().getFills().getFirst().getRadii();
        assertTrue(radii.getTopLeftHorizontalRadius() > 0, name);
        var clip = assertInstanceOf(Region.class, scroll(shell).lookup(".viewport").getClip(), name);
        assertEquals(radii, clip.getBackground().getFills().getFirst().getRadii(), name);
        assertEquals(surface.getLayoutBounds(), clip.getLayoutBounds(), name);
    }

    private static void assertPlainClip(ScrollPane pane, String name) {
        var viewport = (Region) pane.lookup(".viewport");
        var clip = assertInstanceOf(Rectangle.class, viewport.getClip(), name);
        assertEquals(0, clip.getArcWidth(), name);
        assertEquals(viewport.getLayoutBounds(), clip.getLayoutBounds(), name);
    }

    private static Color fill(Region region) {
        return (Color) region.getBackground().getFills().getFirst().getFill();
    }

    // The thumb at the top and at the end. On iOS it is 3 px wide and 3 px from the edge, same as in every pane.
    @FxTest
    public void scrollBarStaysInsideTheCorners() {
        FxTestToolkit.runAndWait(() -> {
            checkScrollBar(MobileOs.IOS, 1210, 834, sheet(1500, Detent.CONTENT), "centered card");
            checkScrollBar(MobileOs.IOS, 1210, 834, sheet(1500, Detent.LARGE, Detent.MEDIUM), "card with detents");
            checkScrollBar(MobileOs.IOS, 393, 852, sheet(1500, Detent.CONTENT), "iPhone's card");
            checkScrollBar(MobileOs.IOS, 393, 852, sheet(1500, Detent.height(300)), "iPhone's card at part of its height");
            checkScrollBar(MobileOs.IOS, 393, 852, sheet(1500, Detent.MEDIUM, Detent.LARGE), "iPhone at large");
            checkScrollBar(MobileOs.IOS, 852, 393, sheet(1500, Detent.LARGE), "full screen");
            checkScrollBar(MobileOs.ANDROID, 393, 852, sheet(1500, Detent.CONTENT), "Android");
        });
    }

    // The scroll bar of UIKit on an iPhone. At large() it ends above the round corner of the display, which only an iPhone
    // with a home indicator has. The other sheets are not measured, and their bars end at the round corners.
    @FxTest
    public void scrollBarEndsAsInUIKit() {
        FxTestToolkit.runAndWait(() -> {
            for (double safeBottom : new double[]{34, 0}) {
                var shell = shell(393, 852);
                shell.safeAreaProperty().set(new Insets(24, 0, safeBottom, 0));
                String name = "safe area " + safeBottom;
                var bottomSheet = sheet(1500, Detent.MEDIUM, Detent.LARGE);
                bottomSheet.show(shell);
                waitForIdleAndLayOut(shell);
                checkBarEnds(shell, 39.33, 48, name + " at medium");
                bottomSheet.setSelectedDetent(Detent.LARGE);
                waitForIdleAndLayOut(shell);
                checkBarEnds(shell, 41, safeBottom > 0 ? 58 : 3, name + " at large");
                setKeyboardOverlap(shell, 300);
                checkBarEnds(shell, 41, 3, name + " above the keyboard");

                var docking = shell(393, 852);
                docking.safeAreaProperty().set(new Insets(24, 0, safeBottom, 0));
                docking.getCurrentPage().setBottomSheet(sheet(1500, Detent.LARGE));
                waitForIdleAndLayOut(docking);
                checkBarEnds(docking, 41, safeBottom > 0 ? 58 : 3, name + " docked");
                docking.addTab("Other", Icons.CHECK, new Page("Other", new StackPane()));
                waitForIdleAndLayOut(docking);
                checkBarEnds(docking, 41, 3, name + " docked above the tab bar");
            }
            var page = sheet(1500, Detent.LARGE);
            page.setSizing(Sizing.PAGE);
            checkBarEnds(834, 1210, page, 39, 3, "page sheet");
            var card = sheet(1500, Detent.MEDIUM, Detent.LARGE);
            card.setSizing(Sizing.PAGE);
            checkBarEnds(834, 1210, card, 37, 22, "page sheet at medium");
            checkBarEnds(1210, 834, sheet(1500, Detent.LARGE, Detent.MEDIUM), 32, 32, "form sheet above the bottom");
            checkBarEnds(1210, 834, sheet(1500, Detent.LARGE), 32, 32, "form sheet in the middle");
            checkBarEnds(852, 393, sheet(1500, Detent.LARGE), 3, 3, "full screen");
        });
    }

    private static void checkBarEnds(double width, double height, BottomSheet bottomSheet, double top, double bottom, String name) {
        var shell = shell(width, height);
        bottomSheet.show(shell);
        waitForIdleAndLayOut(shell);
        checkBarEnds(shell, top, bottom, name);
    }

    // [px] the distances from the ends of the sheet to the ends of the thumb, on whole pixels
    private static void checkBarEnds(Shell shell, double top, double bottom, String name) {
        var scroll = scroll(shell);
        var card = Nodes.getSceneBounds(scroll.lookup(".surface"));
        var thumb = verticalBar(scroll).lookup(".thumb");
        scroll.setVvalue(0);
        waitForIdleAndLayOut(shell);
        assertEquals(Math.rint(top), Nodes.getSceneBounds(thumb).getMinY() - card.getMinY(), 0.01, name + " top");
        scroll.setVvalue(1);
        waitForIdleAndLayOut(shell);
        assertEquals(Math.rint(bottom), card.getMaxY() - Nodes.getSceneBounds(thumb).getMaxY(), 0.01, name + " bottom");
    }

    // a list in a sheet, which ends above the bottom padding of the sheet, and the content of a popover
    @FxTest
    public void scrollBarOfAListAndAPopoverStaysInsideTheCorners() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (double[] size : new double[][]{{393, 852}, {1210, 834}}) {
                    for (var detents : new Detent[][]{{Detent.CONTENT}, {Detent.MEDIUM, Detent.LARGE}}) {
                        var shell = shell(platform, size[0], size[1]);
                        var list = new Region();
                        list.setPrefHeight(1500);
                        var bottomSheet = new BottomSheet("Sheet").addScrollArea(list).setDetents(detents);
                        bottomSheet.show(shell);
                        waitForIdleAndLayOut(shell);
                        bottomSheet.setSelectedDetent(bottomSheet.getLargestDetent());
                        waitForIdleAndLayOut(shell);
                        checkThumb(shell, (ScrollPane) scroll(shell).lookup(".sheet-list"), (Region) scroll(shell).lookup(".surface"),
                                platform + " list " + size[0] + " " + detents[0]);
                    }
                }
                var shell = shell(platform, 1210, 834);
                var content = new Region();
                content.setPrefHeight(1500);
                var popover = new Popover(content);
                popover.show(shell.lookup(".top-app-bar"));
                waitForIdleAndLayOut(shell);
                checkThumb(shell, (ScrollPane) popover.lookup(".popover-scroll"), (Region) popover.lookup(".bubble"), platform + " popover");
            }
        });
    }

    private static void checkScrollBar(MobileOs platform, double width, double height, BottomSheet bottomSheet, String name) {
        var shell = shell(platform, width, height);
        bottomSheet.show(shell);
        waitForIdleAndLayOut(shell);
        bottomSheet.setSelectedDetent(bottomSheet.getLargestDetent());
        waitForIdleAndLayOut(shell);
        checkThumb(shell, scroll(shell), (Region) scroll(shell).lookup(".surface"), name);
        double right = Nodes.getSceneBounds(scroll(shell).lookup(".surface")).getMaxX();
        var thumb = verticalBar(scroll(shell)).lookup(".thumb");
        assertEquals(platform.isIos() ? 3 : 4, Nodes.getSceneBounds(thumb).getWidth(), name);
        assertEquals(right - (platform.isIos() ? 3 : 0), Nodes.getSceneBounds(thumb).getMaxX(), 0.01, name);
    }

    private static void checkThumb(Shell shell, ScrollPane scroll, Region surface, String name) {
        var card = Nodes.getSceneBounds(surface);
        var radii = surface.getBackground().getFills().getFirst().getRadii();
        double top = radii.getTopRightHorizontalRadius();
        double bottom = radii.getBottomRightHorizontalRadius();
        for (double value : new double[]{0, 1}) {
            scroll.setVvalue(value);
            waitForIdleAndLayOut(shell);
            var thumb = Nodes.getSceneBounds(verticalBar(scroll).lookup(".thumb"));
            String at = name + " at " + value + ": " + thumb + " in " + card;
            assertTrue(thumb.getHeight() > 0, at);
            double right = card.getMaxX() - thumb.getMaxX();
            assertTrue(thumb.getMinY() - card.getMinY() >= cornerEdge(top, right), at);
            assertTrue(card.getMaxY() - thumb.getMaxY() >= cornerEdge(bottom, right), at);
        }
    }

    // [px] the distance from the end of a side to the edge of the round corner, at the given distance inside of the side
    private static double cornerEdge(double radius, double inside) {
        return radius <= inside ? 0 : radius - Math.sqrt(radius * radius - (radius - inside) * (radius - inside));
    }

    private static ScrollBar verticalBar(ScrollPane scroll) {
        return scroll.getChildrenUnmodifiable().stream().filter(ScrollBar.class::isInstance).map(ScrollBar.class::cast)
                .filter(bar -> bar.getOrientation() == Orientation.VERTICAL).findFirst().orElseThrow();
    }

    @FxTest
    public void fullScreenHasNoCornersAndNoGrabber() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(393, 852);
            var bottomSheet = sheet(1500, Detent.MEDIUM, Detent.LARGE);
            bottomSheet.show(shell);
            bottomSheet.setSelectedDetent(Detent.LARGE);
            waitForIdleAndLayOut(shell);
            var grab = (Region) scroll(shell).lookup(".grab");
            assertNotEquals(Color.TRANSPARENT, grab.getBackground().getFills().getFirst().getFill());
            // the styles change one pulse after the layout of the new size
            resize(shell, 852, 393);
            waitForIdleAndLayOut(shell);
            assertEquals(0, cornerRadius(shell));
            assertEquals(Color.TRANSPARENT, grab.getBackground().getFills().getFirst().getFill());
            resize(shell, 393, 852);
            waitForIdleAndLayOut(shell);
            assertTrue(cornerRadius(shell) > 0);
        });
    }

    // also the area of the status bar, and what shows beside the round corners of the keyboard
    @FxTest
    public void scrimCoversTheWindowWithTheKeyboard() {
        FxTestToolkit.runAndWait(() -> {
            for (double[] size : new double[][]{{393, 852}, {1210, 834}}) {
                var shell = shell(size[0], size[1]);
                sheet(300, Detent.CONTENT).show(shell);
                waitForIdleAndLayOut(shell);
                setKeyboardOverlap(shell, 336);
                var scrim = Nodes.getSceneBounds(shell.getScene().getRoot().lookup(".overlay .scrim"));
                assertEquals(new BoundingBox(0, 0, size[0], size[1]), scrim);
            }
        });
    }

    // the grabber of UIKit does not move the content, and the handle of Compose is 32 wide
    @FxTest
    public void grabberAsInUIKit() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (double[] size : new double[][]{{393, 852}, {1210, 834}}) {
                    var shell = shell(platform, size[0], size[1]);
                    var bottomSheet = sheet(1500, Detent.MEDIUM, Detent.LARGE);
                    bottomSheet.show(shell);
                    waitForIdleAndLayOut(shell);
                    var card = card(shell);
                    var grab = Nodes.getSceneBounds(scroll(shell).lookup(".grab"));
                    boolean ios = platform.isIos();
                    String name = platform + " " + size[0];
                    assertEquals(ios ? 60 : 32, grab.getWidth(), name);
                    assertEquals(4, grab.getHeight(), name);
                    assertEquals(ios ? 6 : 8, grab.getMinY() - card.getMinY(), 0.01, name);
                    assertEquals(card.getCenterX(), grab.getCenterX(), 0.5, name);
                    assertEquals(12, Nodes.getSceneBounds(bottomSheet.lookup(".title")).getMinY() - card.getMinY(), 0.01, name + " title");
                }
            }
        });
    }

    // 32 at all corners like in UIKit, except for a page sheet that is as wide as the window
    @FxTest
    public void cornersAsInUIKit() {
        FxTestToolkit.runAndWait(() -> {
            for (double[] size : new double[][]{{1210, 834}, {834, 1210}}) {
                for (var sizing : Sizing.values()) {
                    boolean wide = sizing == Sizing.PAGE && size[0] < 1000;
                    var shell = shell(size[0], size[1]);
                    var bottomSheet = sheet(1500, Detent.MEDIUM, Detent.LARGE);
                    bottomSheet.setSizing(sizing);
                    bottomSheet.show(shell);
                    waitForIdleAndLayOut(shell);
                    String name = size[0] + " " + sizing;
                    assertEquals(wide ? new CornerRadii(37, 37, 22, 22, false) : new CornerRadii(32), corners(shell), name + " medium");
                    bottomSheet.setSelectedDetent(Detent.LARGE);
                    waitForIdleAndLayOut(shell);
                    assertEquals(wide ? new CornerRadii(39, 39, 0, 0, false) : new CornerRadii(32), corners(shell), name + " large");
                    bottomSheet.setDetents(Detent.CONTENT);
                    waitForIdleAndLayOut(shell);
                    assertEquals(new CornerRadii(32), corners(shell), name + " centered");
                }
            }
        });
    }

    private static void check(double width, double height, double content, double[] frame, String form, Detent... detents) {
        check(width, height, sheet(content, detents), frame, form);
    }

    private static void checkPage(double width, double height, double content, double[] frame, String form, Detent... detents) {
        var bottomSheet = sheet(content, detents);
        bottomSheet.setSizing(Sizing.PAGE);
        check(width, height, bottomSheet, frame, form);
    }

    private static void check(double width, double height, BottomSheet bottomSheet, double[] frame, String form) {
        var shell = shell(width, height);
        bottomSheet.show(shell);
        waitForIdleAndLayOut(shell);
        String name = width + " x " + height + " " + bottomSheet.getDetents() + " " + bottomSheet.getSizing();
        assertFrame(frame, card(shell), name);
        var states = scroll(shell).getPseudoClassStates();
        assertEquals(form != NO_CARD, states.contains(PseudoClass.getPseudoClass("card")), name + " card");
        assertEquals(form == BOTTOM || form == CENTERED, states.contains(PseudoClass.getPseudoClass("form")), name + " form");
        assertEquals(form == CENTERED, states.contains(PseudoClass.getPseudoClass("centered")), name + " centered");
    }

    // the tolerance covers the rounding to pixels and of the medium height
    private static void assertFrame(double[] frame, Bounds card, String name) {
        assertArrayEquals(frame, new double[]{card.getMinX(), card.getMinY(), card.getWidth(), card.getHeight()}, 0.8, name + " " + card);
    }

    // with content that gives the whole sheet this height
    private static BottomSheet sheet(double height, Detent... detents) {
        var cell = new Region() {
            // measured again if the padding of the sheet changed
            @Override
            public Orientation getContentBias() {
                return Orientation.HORIZONTAL;
            }

            @Override
            protected double computePrefHeight(double width) {
                var sheet = (BottomSheet) getParent();
                double others = sheet.getChildren().stream().filter(node -> node != this).mapToDouble(node -> node.prefHeight(width)).sum();
                return height - others - sheet.snappedTopInset() - sheet.snappedBottomInset();
            }
        };
        cell.setMinHeight(Region.USE_PREF_SIZE);
        return new BottomSheet("Sheet").add(cell).setDetents(detents);
    }

    private static Shell shell(double width, double height) {
        return shell(MobileOs.IOS, width, height);
    }

    private static Shell shell(MobileOs platform, double width, double height) {
        var shell = new Shell();
        shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
        var scene = new Scene(new MobileRoot(shell), width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        // a phone in landscape has no status bar
        shell.safeAreaProperty().set(new Insets(height < 480 ? 0 : 24, 0, 20, 0));
        FxTestToolkit.runLayoutPulse(scene);
        return shell;
    }

    private static void resize(Shell shell, double width, double height) {
        ((Region) shell.getScene().getRoot()).resize(width, height);
        waitForIdleAndLayOut(shell);
    }

    private static void setKeyboardOverlap(Shell shell, double height) {
        ((MobileRoot) shell.getScene().getRoot()).setKeyboardOverlap(height, Duration.ZERO, null);
        FxTestToolkit.runLayoutPulse(shell.getScene());
    }

    private static void waitForIdleAndLayOut(Shell shell) {
        FxTestToolkit.waitForIdle();
        FxTestToolkit.runLayoutPulse(shell.getScene());
    }

    private static double cornerRadius(Shell shell) {
        return corners(shell).getTopLeftHorizontalRadius();
    }

    private static CornerRadii corners(Shell shell) {
        return ((Region) scroll(shell).lookup(".surface")).getBackground().getFills().getFirst().getRadii();
    }

    private static ScrollPane scroll(Shell shell) {
        return (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
    }

    private static Bounds card(Shell shell) {
        return Nodes.getSceneBounds(scroll(shell).lookup(".viewport"));
    }

    private static void fire(ScrollPane target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 400, sceneY, 400, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static final String CENTERED = "centered";
    private static final String BOTTOM = "bottom";
    private static final String CARD = "card";
    private static final String NO_CARD = "no card";

}
