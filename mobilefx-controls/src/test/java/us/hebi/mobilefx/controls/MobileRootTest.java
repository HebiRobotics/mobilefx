package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.TransitionEvent;
import javafx.geometry.BoundingBox;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The root's content below its six layers, the sizes it takes from the content, and what the layers
 * promise, counted over the pulses of a showing scene: an overlay never lays out or restyles the content,
 * the content never lays out an overlay, an empty layer lets a press through and a scrim takes it, also
 * with a transparent fill. The keyboard and back reach the overlays only. A new content shows settled in its first frame
 * and takes no focus that the old one had.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class MobileRootTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void contentBelowTheLayers() {
        FxTester.runAndWait(() -> {
            var content = new Counting();
            var root = new MobileRoot(content);
            var children = root.getChildrenUnmodifiable();
            assertEquals(1 + Layer.values().length, children.size());
            assertSame(content, children.get(0));
            for (Layer layer : Layer.values()) {
                var region = root.getLayer(layer);
                assertSame(region, children.get(1 + layer.ordinal()), "bottom to top: " + layer);
                assertFalse(region.isManaged(), layer + " is a layout root");
                assertFalse(region.isPickOnBounds(), layer.toString());
                assertNull(region.getBackground(), layer + " draws nothing");
                assertNull(region.getBorder(), layer.toString());
                assertTrue(region.getChildrenUnmodifiable().isEmpty(), layer.toString());
                assertEquals(layer == Layer.MAGNIFIER, region.isMouseTransparent(), layer.toString());
            }
            assertArrayEquals(new Layer[]{Layer.FULL_SCREEN, Layer.SHEET, Layer.DIALOG, Layer.POPOVER, Layer.SNACKBAR, Layer.TEXT_HANDLE,
                            Layer.MENU, Layer.TOOLTIP, Layer.MAGNIFIER, Layer.SYSTEM_OVERLAY},
                    Layer.values());
            // the text handles, the lens over a text and the system's are no overlays
            assertArrayEquals(new Layer[]{Layer.SHEET, Layer.DIALOG, Layer.POPOVER, Layer.SNACKBAR, Layer.MENU, Layer.TOOLTIP},
                    MobileRoot.OVERLAYS);

            // an app's overlay goes above sheets and dialogs and below menus
            var overlay = new Region();
            root.showOverlay(overlay);
            root.showOverlay(overlay);
            assertEquals(List.of(overlay), root.getLayer(Layer.POPOVER).getChildrenUnmodifiable());
            root.hideOverlay(overlay);
            assertTrue(root.getLayer(Layer.POPOVER).getChildrenUnmodifiable().isEmpty());

            var other = new Region();
            root.setContent(other);
            assertSame(other, children.get(0), "still below the layers");
            assertNull(content.getParent());
            root.setContent(null);
            assertEquals(Layer.values().length, children.size());
        });
    }

    @FxTest
    public void sizesAreTheContents() {
        FxTester.runAndWait(() -> {
            var content = new Region() {
                @Override
                public Orientation getContentBias() {
                    return Orientation.HORIZONTAL;
                }

                @Override
                protected double computePrefHeight(double width) {
                    return width < 0 ? 100 : 2 * width;
                }
            };
            content.setMinSize(10, 20);
            content.setPrefWidth(300);
            content.setMaxSize(400, 800);
            var root = new MobileRoot(content);
            // a wide card on a layer does not grow the root
            var overlay = new Region();
            overlay.setMinSize(2000, 2000);
            root.showOverlay(overlay);

            assertEquals(10, root.minWidth(-1));
            assertEquals(20, root.minHeight(-1));
            assertEquals(300, root.prefWidth(-1));
            assertEquals(Orientation.HORIZONTAL, root.getContentBias());
            assertEquals(600, root.prefHeight(300), "the content's height at that width");
            assertEquals(400, root.maxWidth(-1));
            assertEquals(800, root.maxHeight(-1));

            root.resize(300, 600);
            root.layout();
            assertEquals(300, content.getWidth());
            assertEquals(600, content.getHeight());
            for (Layer layer : Layer.values()) {
                assertEquals(300, root.getLayer(layer).getWidth(), layer.toString());
                assertEquals(600, root.getLayer(layer).getHeight(), layer.toString());
            }
            assertEquals(300, overlay.getWidth(), "an overlay gets its layer's size");
            assertEquals(600, overlay.getHeight());

            assertEquals(Double.MAX_VALUE, new MobileRoot().maxWidth(-1));
            assertEquals(0, new MobileRoot().prefHeight(-1));
        });
    }

    // a text handle and the lens over a text keep the size and place their control gave them, and no overlay code sees them
    @FxTest
    public void textLayersLeaveTheirNodesAlone() {
        FxTester.runAndWait(() -> {
            for (Layer layer : new Layer[]{Layer.TEXT_HANDLE, Layer.MAGNIFIER}) {
                var root = new MobileRoot(new Region());
                var handle = new Region();
                handle.setManaged(false);
                handle.resizeRelocate(40, 50, 10, 20);
                root.getLayer(layer).children().add(handle);
                root.resize(300, 600);
                root.layout();
                assertEquals(new BoundingBox(40, 50, 10, 20), handle.getBoundsInParent(), layer.toString());
                assertTrue(root.overlays().isEmpty(), layer.toString());
                assertFalse(root.back(), layer.toString());
            }
        });
    }

    // a native view's cut goes right above what holds its view, places itself and is no child a screen reader gets
    @FxTest
    public void cutRightAboveItsContent() {
        FxTester.runAndWait(() -> {
            var view = new Region();
            var content = new StackPane(view);
            var root = new MobileRoot(content);
            var children = root.getChildrenUnmodifiable();
            var cut = new Region();
            cut.resizeRelocate(40, 50, 10, 20);
            root.addCut(cut, view);
            assertSame(cut, children.get(1), "above the content, below the layers");
            assertSame(root.getLayer(Layer.FULL_SCREEN), children.get(2));
            assertFalse(cut.isManaged());
            assertTrue(cut.isMouseTransparent());
            root.resize(300, 600);
            root.layout();
            assertEquals(new BoundingBox(40, 50, 10, 20), cut.getBoundsInParent(), "not laid out");
            assertEquals(300, content.getWidth());
            assertFalse(((List<?>) root.queryAccessibleAttribute(AccessibleAttribute.CHILDREN)).contains(cut));

            var inCover = new Region();
            root.showFullScreen(new StackPane(inCover));
            var coverCut = new Region();
            root.addCut(coverCut, inCover);
            assertSame(coverCut, children.get(children.indexOf(root.getLayer(Layer.FULL_SCREEN)) + 1), "above the full-screen layer");
            assertSame(root.getLayer(Layer.SHEET), children.get(children.indexOf(coverCut) + 1));
            assertFalse(((List<?>) root.queryAccessibleAttribute(AccessibleAttribute.CHILDREN)).contains(coverCut));

            root.removeCut(cut);
            root.removeCut(coverCut);
            assertNull(cut.getParent());
            assertNull(coverCut.getParent());
            assertEquals(1 + Layer.values().length, children.size());
        });
    }

    @FxTest
    public void nearestRootAboveTheNode() {
        FxTester.runAndWait(() -> {
            var node = new Region();
            var inner = new MobileRoot(new StackPane(node));
            var beside = new Region();
            var outer = new MobileRoot(new StackPane(inner, beside));
            assertSame(inner, MobileRoot.of(node), "the inner one of two, as a sampler page in a frame");
            assertSame(inner, MobileRoot.of(inner));
            assertSame(outer, MobileRoot.of(beside));
            var overlay = new Region();
            outer.showOverlay(overlay);
            assertSame(outer, MobileRoot.of(overlay), "also from one of its overlays");
            assertNull(MobileRoot.of(new StackPane(new Region()).getChildren().get(0)), "none, the stock window shows");
            assertNull(MobileRoot.of(null));
        });
    }

    @FxTest
    public void overlayNeverLaysOutTheContentAsSceneRoot() throws Exception {
        overlayNeverLaysOutTheContent(false);
    }

    @FxTest
    public void overlayNeverLaysOutTheContentInAFrame() throws Exception {
        overlayNeverLaysOutTheContent(true);
    }

    // open, move, resize and close of an overlay on every layer
    private static void overlayNeverLaysOutTheContent(boolean nested) throws Exception {
        var content = FxTester.runAndWait(Counting::new);
        var root = show(content, nested);
        for (Layer layer : MobileRoot.OVERLAYS) {
            var overlay = FxTester.runAndWait(CardOverlay::new);
            int contentLayouts = content.layouts;
            int rootLayouts = root.layouts;

            FxTester.runAndWait(() -> root.show(layer, overlay));
            FxTester.waitForEvents();
            assertTrue(overlay.layouts > 0, layer + ": laid out when it shows");
            FxTester.runAndWait(() -> {
                assertEquals(root.getWidth(), overlay.getWidth(), layer.toString());
                assertEquals(root.getHeight(), overlay.getHeight(), layer.toString());
            });

            // moves, e.g. after its opener
            int layouts = overlay.layouts;
            FxTester.runAndWait(overlay::requestLayout);
            FxTester.waitForEvents();
            assertEquals(layouts + 1, overlay.layouts, layer + ": laid out when it asks");

            // its card grows, e.g. a submenu's rows
            FxTester.runAndWait(() -> overlay.card.setPrefSize(160, 240));
            FxTester.waitForEvents();
            assertEquals(layouts + 2, overlay.layouts, layer + ": laid out for its card");
            assertEquals(240, FxTester.runAndWait(overlay.card::getHeight), layer.toString());

            FxTester.runAndWait(() -> root.hide(layer, overlay));
            FxTester.waitForEvents();

            assertEquals(contentLayouts, content.layouts, layer + ": the content was not laid out");
            assertEquals(rootLayouts, root.layouts, layer + ": nor the root");
        }
    }

    @FxTest
    public void contentNeverLaysOutAnOverlayAsSceneRoot() throws Exception {
        contentNeverLaysOutAnOverlay(false);
    }

    @FxTest
    public void contentNeverLaysOutAnOverlayInAFrame() throws Exception {
        contentNeverLaysOutAnOverlay(true);
    }

    private static void contentNeverLaysOutAnOverlay(boolean nested) throws Exception {
        var content = FxTester.runAndWait(Counting::new);
        var root = show(content, nested);
        var overlays = new ArrayList<CardOverlay>();
        FxTester.runAndWait(() -> {
            for (Layer layer : MobileRoot.OVERLAYS) {
                var overlay = new CardOverlay();
                overlays.add(overlay);
                root.show(layer, overlay);
            }
        });
        FxTester.waitForEvents();
        int contentLayouts = content.layouts;
        int rootLayouts = root.layouts;
        int[] overlayLayouts = overlays.stream().mapToInt(overlay -> overlay.layouts).toArray();
        assertTrue(overlayLayouts[0] > 0);

        // the page lays itself out, e.g. a label's text changed
        FxTester.runAndWait(() -> content.child.setPrefSize(120, 90));
        FxTester.waitForEvents();
        assertEquals(contentLayouts + 1, content.layouts, "the content was laid out");
        FxTester.runAndWait(content::requestLayout);
        FxTester.waitForEvents();
        assertEquals(contentLayouts + 2, content.layouts);
        assertArrayEquals(overlayLayouts, overlays.stream().mapToInt(overlay -> overlay.layouts).toArray(), "no overlay was laid out");
        // the content is managed and asks its parent, whose layout finds every layer at its size
        assertEquals(rootLayouts + 2, root.layouts);

        // a new size reaches the overlays, e.g. a rotation
        FxTester.runAndWait(() -> {
            if (nested) {
                content.setPrefSize(FRAME_WIDTH - 40, FRAME_HEIGHT - 40);
                content.setMaxSize(FRAME_WIDTH - 40, FRAME_HEIGHT - 40);
            } else {
                root.getScene().getWindow().setHeight(root.getScene().getWindow().getHeight() - 40);
            }
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            for (int i = 0; i < overlays.size(); i++) {
                assertEquals(overlayLayouts[i] + 1, overlays.get(i).layouts, "laid out at the new size");
                assertEquals(root.getHeight(), overlays.get(i).getHeight());
            }
        });
    }

    @FxTest
    public void overlayNeverRestylesTheContent() throws Exception {
        var label = FxTester.runAndWait(() -> new CountingRegion());
        var content = FxTester.runAndWait(Counting::new);
        FxTester.runAndWait(() -> content.add(label));
        var root = show(content, false);
        FxTester.runAndWait(() -> root.getScene().getStylesheets().add(COUNTED));
        FxTester.waitForEvents();

        // the count is one of CSS passes over the node
        int before = label.styled;
        FxTester.runAndWait(() -> label.pseudoClassStateChanged(PseudoClass.getPseudoClass("test"), true));
        FxTester.waitForEvents();
        assertTrue(label.styled > before, "a restyled node counts");

        for (Layer layer : MobileRoot.OVERLAYS) {
            var overlay = FxTester.runAndWait(CardOverlay::new);
            var text = FxTester.runAndWait(() -> new CountingRegion());
            before = label.styled;

            FxTester.runAndWait(() -> {
                overlay.card.getChildren().add(text);
                root.show(layer, overlay);
            });
            FxTester.waitForEvents();
            assertTrue(text.styled > 0, layer + ": the overlay was styled");

            // a row lights up
            int styled = text.styled;
            FxTester.runAndWait(() -> text.pseudoClassStateChanged(PseudoClass.getPseudoClass("test"), true));
            FxTester.waitForEvents();
            assertTrue(text.styled > styled, layer + ": the overlay was restyled");

            FxTester.runAndWait(() -> root.hide(layer, overlay));
            FxTester.waitForEvents();
            assertEquals(before, label.styled, layer + ": no CSS pass over the content");
        }
    }

    @FxTest
    public void pressGoesThroughEmptyLayersAndStopsAtAScrim() throws Exception {
        var content = FxTester.runAndWait(Counting::new);
        var root = show(content, false);
        var pressed = new ArrayList<Object>();
        FxTester.runAndWait(() -> root.getScene().addEventFilter(MouseEvent.MOUSE_PRESSED, event -> pressed.add(event.getTarget())));

        // nine empty layers over the content
        press(root, 60, 60);
        assertEquals(List.of(content), pressed);

        // a card without a scrim, e.g. a snackbar or a dropdown on Android: beside it the press goes on
        var overlay = FxTester.runAndWait(CardOverlay::new);
        FxTester.runAndWait(() -> root.showOverlay(overlay));
        FxTester.waitForEvents();
        pressed.clear();
        press(root, CardOverlay.X + 10, CardOverlay.Y + 10);
        assertEquals(List.of(overlay.card), pressed);
        pressed.clear();
        press(root, CardOverlay.X - 10, CardOverlay.Y + 10);
        assertEquals(List.of(content), pressed, "10 px beside the card");

        // a scrim takes it, also one that draws nothing
        FxTester.runAndWait(() -> overlay.addScrim(Background.fill(Color.TRANSPARENT)));
        FxTester.waitForEvents();
        pressed.clear();
        press(root, CardOverlay.X - 10, CardOverlay.Y + 10);
        assertEquals(List.of(overlay.scrim), pressed, "a transparent fill is picked");
        pressed.clear();
        press(root, CardOverlay.X + 10, CardOverlay.Y + 10);
        assertEquals(List.of(overlay.card), pressed);

        // without a fill it is as empty as a layer
        FxTester.runAndWait(() -> overlay.scrim.setBackground(null));
        FxTester.waitForEvents();
        pressed.clear();
        press(root, CardOverlay.X - 10, CardOverlay.Y + 10);
        assertEquals(List.of(content), pressed);

        // a rich tooltip's card takes it above the app's overlay, as a plain tooltip takes none itself
        var tooltip = FxTester.runAndWait(CardOverlay::new);
        FxTester.runAndWait(() -> root.show(Layer.TOOLTIP, tooltip));
        FxTester.waitForEvents();
        pressed.clear();
        press(root, CardOverlay.X + 10, CardOverlay.Y + 10);
        assertEquals(List.of(tooltip.card), pressed);
        FxTester.runAndWait(() -> root.hide(Layer.TOOLTIP, tooltip));
        FxTester.waitForEvents();

        // a menu is above the app's overlay
        var menu = FxTester.runAndWait(CardOverlay::new);
        FxTester.runAndWait(() -> root.show(Layer.MENU, menu));
        FxTester.waitForEvents();
        pressed.clear();
        press(root, CardOverlay.X + 10, CardOverlay.Y + 10);
        assertEquals(List.of(menu.card), pressed);
    }

    @FxTest
    public void keyboardReachesTheOverlaysOnly() throws Exception {
        var content = FxTester.runAndWait(Counting::new);
        var root = show(content, true);
        var overlay = FxTester.runAndWait(CardOverlay::new);
        FxTester.runAndWait(() -> root.showOverlay(overlay));
        FxTester.waitForEvents();
        int contentLayouts = content.layouts;
        int rootLayouts = root.layouts;
        int layouts = overlay.layouts;
        assertEquals(0, FxTester.runAndWait(root::getKeyboardOverlap));

        // the frame ends above the scene's bottom edge, which the keyboard covers first
        double below = FxTester.runAndWait(() -> root.getScene().getHeight() - Nodes.sceneBounds(root).getMaxY());
        assertTrue(below > 0);
        FxTester.runAndWait(() -> root.applyKeyboard(below + 200, Duration.ZERO, null));
        assertEquals(200, FxTester.runAndWait(root::getKeyboardOverlap), 0.01);
        FxTester.waitForEvents();
        assertEquals(layouts + 1, overlay.layouts, "laid out again at the same size, to place its card by the keyboard");

        // under reduced motion without the system's animation
        FxTester.runAndWait(() -> {
            root.getScene().getPreferences().setReducedMotion(true);
            root.applyKeyboard(0, Duration.millis(250), null);
            assertEquals(0, root.getKeyboardOverlap());
            root.getScene().getPreferences().setReducedMotion(null);
        });
        FxTester.waitForEvents();
        assertEquals(layouts + 2, overlay.layouts);
        assertEquals(contentLayouts, content.layouts, "the content was not laid out");
        assertEquals(rootLayouts, root.layouts);
    }

    @FxTest
    public void keyboardOverlapFollowsTheRoot() throws Exception {
        var root = show(FxTester.runAndWait(Counting::new), true);
        double below = FxTester.runAndWait(() -> root.getScene().getHeight() - Nodes.sceneBounds(root).getMaxY());
        FxTester.runAndWait(() -> {
            root.applyKeyboard(below + 200, Duration.ZERO, null);
            assertEquals(below + 200, root.getHostKeyboardOverlap(), 0.01);
            assertEquals(200, root.keyboardOverlapProperty().get(), 0.01, "less by the scene below the root");

            root.setTranslateY(50);
            assertEquals(250, root.keyboardOverlapProperty().get(), 0.01, "moved down, closer to the keyboard");
            assertEquals(root.keyboardOverlapProperty().get(), root.getKeyboardOverlap());
            root.applyKeyboard(0, Duration.ZERO, null);
            assertEquals(0, root.getKeyboardOverlap());
        });
    }

    @FxTest
    public void backClosesTheTopmostOverlay() {
        FxTester.runAndWait(() -> {
            var root = new MobileRoot(new Region());
            assertFalse(root.back(), "nothing shows");
            var closed = new ArrayList<Layer>();
            for (Layer layer : MobileRoot.OVERLAYS) {
                root.show(layer, new Closing(root, layer, closed));
            }
            // an app's overlay closes by the app
            var own = new Region();
            root.showOverlay(own);
            var leaving = new Closing(root, Layer.MENU, closed);
            leaving.showing = false;
            root.show(Layer.MENU, leaving);

            for (int i = 0; i < 5; i++) {
                assertTrue(root.back());
            }
            assertEquals(List.of(Layer.TOOLTIP, Layer.MENU, Layer.POPOVER, Layer.DIALOG, Layer.SHEET), closed);
            assertFalse(root.back(), "a snackbar stays, as Android's takes no back");
            assertEquals(1, root.getLayer(Layer.SNACKBAR).getChildrenUnmodifiable().size());
            assertEquals(List.of(own), root.getLayer(Layer.POPOVER).getChildrenUnmodifiable());
            assertEquals(List.of(leaving), root.getLayer(Layer.MENU).getChildrenUnmodifiable(), "one that already leaves is left to it");
        });
    }

    // A page set as the content drew what its fields' skins add a pulse late: Android's stock prompt under the label, the
    // stock text fills and the box without :labeled, which then grew and moved its outline down in a transition
    // (Android 16)
    @FxTest
    public void newContentIsSettledInItsFirstFrame() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            var root = FxTester.runAndWait(() -> new MobileRoot(new Region()));
            var scene = FxTester.showScene(() -> {
                var created = new Scene(root, 300, 400);
                created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                created.getPreferences().setColorScheme(ColorScheme.LIGHT);
                return created;
            }, 300, 400);
            FxTester.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL));
            FxTester.waitForEvents();
            var page = FxTester.runAndWait(() -> new VBox());
            var frames = new CopyOnWriteArrayList<List<String>>();
            var transitions = new CopyOnWriteArrayList<String>();
            Runnable pulsed = () -> frames.add(drawn(page));
            FxTester.runAndWait(() -> {
                root.addEventHandler(TransitionEvent.RUN, event -> transitions.add(event.getPropertyName()));
                scene.addPostLayoutPulseListener(pulsed);
                var prompt = new TextField();
                prompt.setPromptText("Prompt text");
                var labeled = new TextField("Ada Lovelace");
                labeled.setPromptText("Name");
                var password = new PasswordField();
                password.setText("secret");
                page.getChildren().addAll(prompt, labeled, password, new TextArea("Several lines\nof text"));
                root.setContent(page);
            });
            FxTester.waitOut(Duration.millis(500));
            FxTester.runAndWait(() -> scene.removePostLayoutPulseListener(pulsed));
            assertEquals(FxTester.runAndWait(() -> drawn(page)), frames.getFirst(), platform + " first frame");
            assertEquals(List.of(), transitions, platform + " transitions");
        }
    }

    // New content, such as the sign-in page at the end of a session, closes the app's sheets and dialogs, as a new
    // rootViewController does. A snackbar and the app's own overlay stay
    @FxTest
    public void newContentClosesTheOldOnesOverlays() {
        FxTester.runAndWait(() -> {
            var app = new VBox();
            var root = new MobileRoot(app);
            var scene = new Scene(root, 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            var sheet = new BottomSheet("Sheet");
            sheet.show(app);
            var results = new ArrayList<ButtonType>();
            var dialog = new SceneDialog("Syncing", null, ButtonType.OK, ButtonType.CANCEL);
            dialog.setCancelable(false);
            dialog.show(app, results::add);
            var snackbar = new Snackbar("Saved");
            snackbar.show(app);
            var overlay = new Region();
            root.showOverlay(overlay);
            assertTrue(sheet.isShowing());
            assertTrue(dialog.isShowing());

            root.setContent(app);
            assertTrue(dialog.isShowing(), "the same content keeps them");
            root.setContent(new VBox());
            assertFalse(sheet.isShowing());
            assertFalse(dialog.isShowing());
            assertEquals(List.of(ButtonType.CANCEL), results, "with its cancel result");
            assertNotNull(snackbar.getParent(), "the snackbar stays");
            assertSame(root.getLayer(Layer.POPOVER), overlay.getParent(), "the app's overlay stays");

            // an Alert without a cancel button closes too, with no result
            var next = new VBox();
            root.setContent(next);
            var alerted = new ArrayList<ButtonType>();
            var details = new ButtonType("Details", ButtonBar.ButtonData.HELP_2);
            var alert = SceneDialog.show(next, new Alert(Alert.AlertType.INFORMATION, "Updated", ButtonType.OK, details),
                    alerted::add);
            root.setContent(new VBox());
            assertFalse(alert.isShowing());
            assertNull(alert.getParent());
            assertEquals(Collections.singletonList(null), alerted, "with no result");
        });
    }

    // A focus that left with the old content goes to the root, not to the new content's first field, whose keyboard
    // would come up (MatrixFX's sign-in)
    @FxTest
    public void newContentTakesNoFocusFromTheOld() throws Exception {
        var signIn = FxTester.runAndWait(() -> new TextField("Ada"));
        var root = FxTester.runAndWait(() -> new MobileRoot(new VBox(signIn)));
        var scene = FxTester.showScene(() -> new Scene(root, 300, 400), 300, 400);
        var search = FxTester.runAndWait(() -> new TextField());
        FxTester.runAndWait(() -> {
            signIn.requestFocus();
            assertSame(signIn, scene.getFocusOwner());
            root.setContent(new VBox(search));
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertSame(root, scene.getFocusOwner(), "the root");
            assertFalse(search.isFocused(), "not the new content's field");
        });
    }

    // The same for a page that a shell pushes: the S20's labeled field 56 px high in its first frame, then 64, with the
    // stock black text
    @FxTest
    public void pushedPageIsSettledInItsFirstFrame() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            var shell = FxTester.runAndWait(() -> {
                var created = new Shell();
                created.addTab("First", Icons.CHECK, page("First", new VBox()));
                return created;
            });
            var scene = FxTester.showScene(() -> {
                var created = new Scene(new MobileRoot(shell), 300, 400);
                created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                created.getPreferences().setColorScheme(ColorScheme.LIGHT);
                return created;
            }, 300, 400);
            // without the slide, which moves the texts
            FxTester.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.OFF));
            FxTester.waitForEvents();
            var content = FxTester.runAndWait(() -> {
                var labeled = new TextField("Ada Lovelace");
                labeled.setPromptText("Name");
                var password = new PasswordField();
                password.setText("secret");
                return new VBox(labeled, password, new TextArea("Several lines\nof text"));
            });
            var frames = new CopyOnWriteArrayList<List<String>>();
            Runnable pulsed = () -> frames.add(drawn(content));
            FxTester.runAndWait(() -> {
                scene.addPostLayoutPulseListener(pulsed);
                shell.push(page("Pushed", content));
            });
            FxTester.waitOut(Duration.millis(500));
            FxTester.runAndWait(() -> scene.removePostLayoutPulseListener(pulsed));
            assertEquals(FxTester.runAndWait(() -> drawn(content)), frames.getFirst(), platform + " first frame");
        }
    }

    private static Page page(String title, Node content) {
        return new Page(title, content);
    }

    // An overlay shown over a page that shows is in its place from its first frame on: sized in the layout pass and
    // placed in it or right after it, in the same pulse
    @FxTest
    public void overlaysAreInPlaceInTheirFirstFrame() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            var button = FxTester.runAndWait(() -> new Button("Anchor"));
            var field = FxTester.runAndWait(() -> new TextField("Ada Lovelace"));
            var page = FxTester.runAndWait(() -> new VBox(16, button, field));
            var root = FxTester.runAndWait(() -> new MobileRoot(page));
            var scene = FxTester.showScene(() -> {
                var created = new Scene(root, 840, 700);
                created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return created;
            }, 840, 700);
            FxTester.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.OFF));
            FxTester.waitForEvents();
            var popover = FxTester.runAndWait(() -> new Popover(new StackPane(new Label("Content"))));
            var side = FxTester.runAndWait(() -> new SideSheet("Filters", new Label("Content")));
            var menu = FxTester.runAndWait(() -> new ContextMenu(new MenuItem("One"), new MenuItem("Two")));
            var textMenu = FxTester.runAndWait(TextMenu::new);
            var lens = FxTester.runAndWait(() -> new Magnifier(field, (Text) field.lookup(".text")));
            Map<String, Runnable> shows = new LinkedHashMap<>();
            shows.put("popover", () -> popover.show(button));
            shows.put("side sheet", () -> side.show(page));
            shows.put("menu", () -> SceneMenu.show(menu, button, 60, 80));
            shows.put("edit menu", () -> textMenu.show(field, field.getLayoutBounds(), field.getLayoutBounds(),
                    Map.of("Copy", () -> {
                    }), platform == MobileOs.IOS));
            shows.put("lens", () -> lens.show(new Point2D(40, field.getHeight() / 2), new Point2D(40, 0), false, false));
            for (var show : shows.entrySet()) {
                var frames = new CopyOnWriteArrayList<String>();
                Runnable pulsed = () -> frames.add(overlays(root));
                FxTester.runAndWait(() -> {
                    scene.addPostLayoutPulseListener(pulsed);
                    show.getValue().run();
                });
                FxTester.waitForEvents();
                FxTester.runAndWait(() -> scene.removePostLayoutPulseListener(pulsed));
                var settled = FxTester.runAndWait(() -> overlays(root));
                assertEquals(settled, frames.getFirst(), platform + " " + show.getKey());
                FxTester.runAndWait(() -> {
                    root.closeForNavigation();
                    root.back();
                    textMenu.hide();
                    lens.hide();
                });
                FxTester.waitForEvents();
            }
        }
    }

    // each layer's overlays and their parts in the scene
    private static String overlays(MobileRoot root) {
        var drawn = new StringBuilder();
        for (Layer layer : Layer.values()) {
            for (Node node : root.getLayer(layer).lookupAll("*")) {
                if (node instanceof Region region && region.isVisible()) {
                    drawn.append(region.getStyleClass()).append(' ').append(Nodes.sceneBounds(region)).append('\n');
                }
            }
        }
        return drawn.toString();
    }

    // The root as the scene's, or in a frame smaller than the scene as a sampler page's, after the first pulses
    private static CountingRoot show(Counting content, boolean nested) throws Exception {
        var root = FxTester.runAndWait(() -> new CountingRoot(content));
        FxTester.showScene(() -> {
            if (nested) {
                content.setPrefSize(FRAME_WIDTH, FRAME_HEIGHT);
                content.setMaxSize(FRAME_WIDTH, FRAME_HEIGHT);
            }
            return new Scene(nested ? new StackPane(root) : root);
        }, 400, 700);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertTrue(content.layouts > 0);
            assertEquals(root.getWidth(), content.getWidth());
            assertEquals(root.getHeight(), content.getHeight());
            if (nested) {
                assertEquals(FRAME_WIDTH, root.getWidth());
                assertEquals(FRAME_HEIGHT, root.getHeight());
            } else {
                assertEquals(root.getScene().getHeight(), root.getHeight());
            }
        });
        return root;
    }

    // picked by the scene, as glass delivers a touch
    private static void press(Node node, double x, double y) {
        FxTester.runAndWait(() -> {
            var at = node.localToScene(x, y);
            Touch.tap(node.getScene(), at.getX(), at.getY());
        });
    }

    // each field's box and outline, and its texts with their size, fill and place
    static List<String> drawn(Parent page) {
        var lines = new ArrayList<String>();
        for (Node child : page.getChildrenUnmodifiable()) {
            var field = (Region) child;
            var line = new StringBuilder(field.getClass().getSimpleName() + " " + field.getLayoutBounds() + " " + field.getPadding());
            field.getBackground().getFills().forEach(fill -> line.append(" ").append(fill.getInsets()));
            for (Node text : field.lookupAll("Text")) {
                line.append(" '").append(((Text) text).getText()).append("' ").append(((Text) text).getFont().getSize())
                        .append(" ").append(((Text) text).getFill()).append(" ").append(text.isVisible())
                        .append(" ").append(Nodes.sceneBounds(text));
            }
            lines.add(line.toString());
        }
        return lines;
    }

    private static class Counting extends Region {

        Counting() {
            child.setPrefSize(100, 50);
            getChildren().add(child);
        }

        void add(Node node) {
            getChildren().add(node);
        }

        @Override
        protected void layoutChildren() {
            layouts++;
            super.layoutChildren();
        }

        final Region child = new Region();
        int layouts;

    }

    private static class CountingRoot extends MobileRoot {

        CountingRoot(Node content) {
            super(content);
        }

        @Override
        protected void layoutChildren() {
            layouts++;
            super.layoutChildren();
        }

        int layouts;

    }

    // Full size as every overlay, with a card that it places itself and nothing drawn around it
    private static class CardOverlay extends Region {

        CardOverlay() {
            setPickOnBounds(false);
            card.setBackground(Background.fill(Color.GRAY));
            card.setPrefSize(100, 100);
            getChildren().add(card);
        }

        void addScrim(Background background) {
            // picked where it is filled, as a layer
            scrim.setPickOnBounds(false);
            scrim.setBackground(background);
            getChildren().add(0, scrim);
        }

        @Override
        protected void layoutChildren() {
            layouts++;
            scrim.resizeRelocate(0, 0, getWidth(), getHeight());
            card.resizeRelocate(X, Y, card.prefWidth(-1), card.prefHeight(-1));
        }

        final Region scrim = new Region();
        final StackPane card = new StackPane();
        int layouts;

        static final double X = 80;
        static final double Y = 120;

    }

    // CssStyleHelper asks for the meta data once per pass over a node that has styles
    private static class CountingRegion extends Region {

        CountingRegion() {
            getStyleClass().add("counted");
        }

        @Override
        public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
            styled++;
            return super.getCssMetaData();
        }

        int styled;

    }

    private static class Closing extends Region implements LayerEntry {

        Closing(MobileRoot root, Layer layer, List<Layer> closed) {
            this.root = root;
            this.layer = layer;
            this.closed = closed;
        }

        @Override
        public boolean isShowing() {
            return showing;
        }

        @Override
        public void hide() {
            closed.add(layer);
            root.hide(layer, this);
        }

        private final MobileRoot root;
        private final Layer layer;
        private final List<Layer> closed;
        boolean showing = true;

    }

    private static final String COUNTED = "data:text/css,.counted { -fx-opacity: 1; } .counted:test { -fx-opacity: 0.5; }";
    private static final double FRAME_WIDTH = 300;
    private static final double FRAME_HEIGHT = 500;

}
