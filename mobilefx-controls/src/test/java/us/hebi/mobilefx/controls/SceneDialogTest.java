package us.hebi.mobilefx.controls;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.ButtonBarSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;
import us.hebi.mobilefx.controls.motion.SpringTransitions;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Each button closes the dialog with its type, back uses the button that closes the window of a Dialog, and the scrim
 * only cancels on Android. The pane has the width of the platform and shows a message of any length completely. On
 * Android the buttons are text buttons as wide as their labels, with the confirming one last, also in a plain
 * DialogPane. On iOS the dialog is the card of UIAlertController with capsules, and Cancel is the first of two or the
 * last of a stack. The pane of a Dialog or Alert has no header band and no desktop icon. A closed dialog gives the
 * focus back to the node that had it, and a scrolled page stays where it is.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SceneDialogTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void buttonsBackAndScrim() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = new Shell();
                var scene = new Scene(new MobileRoot(shell), 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                // closes at once
                scene.getPreferences().setReducedMotion(true);
                var results = new ArrayList<ButtonType>();

                var dialog = new SceneDialog("Delete?", "The arm and its 3 modules", ButtonType.OK, ButtonType.CANCEL);
                dialog.show(shell, results::add);
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                double width = dialog.getDialogPane().getWidth();
                if (platform.isIos()) {
                    assertEquals(320, width);
                } else {
                    assertTrue(width >= 280 && width <= 560, "Android at " + width);
                }
                ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).fire();
                assertEquals(ButtonType.OK, results.get(0));
                assertNull(dialog.getParent());

                dialog.show(shell, results::add);
                assertTrue(shell.back());
                assertEquals(ButtonType.CANCEL, results.get(1));

                dialog.show(shell, results::add);
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                var scrim = dialog.lookup(".scrim");
                scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_PRESSED));
                scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_RELEASED));
                assertEquals(platform.isAndroid(), dialog.getParent() == null, platform.name());
            });
        }
    }

    @FxTest
    public void showingUntilItStartsToLeave() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            var dialog = new SceneDialog("Delete?", "The arm", ButtonType.OK, ButtonType.CANCEL);
            assertFalse(dialog.isShowing());

            dialog.show(shell, null);
            assertTrue(dialog.isShowing());
            dialog.close(ButtonType.OK);
            assertNotNull(dialog.getParent(), "still fading out");
            assertFalse(dialog.isShowing());
        });
    }

    // Shown from a page that has already left. Compose shows nothing if the scope is gone, and UIKit shows nothing for a
    // view outside of the window.
    @FxTest
    public void nodeInNoSceneShowsNothing() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var results = new ArrayList<ButtonType>();
            var dialog = new SceneDialog("Delete?", "The arm", ButtonType.OK, ButtonType.CANCEL);
            dialog.show(new Shell(), results::add);
            assertFalse(dialog.isShowing());
            assertNull(dialog.getParent());
            assertEquals(Arrays.asList((ButtonType) null), results);
        });
    }

    @FxTest
    public void promptConfirmAndChoiceCallBackOnlyWithAResult() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            var results = new ArrayList<Object>();

            var prompt = SceneDialog.prompt(shell, "Rename", "The arm's new name", results::add);
            ((TextField) prompt.lookup(".text-field")).setText("Left arm");
            ((Button) prompt.getDialogPane().lookupButton(ButtonType.OK)).fire();
            assertNull(prompt.getParent());
            SceneDialog.prompt(shell, "Rename", null, results::add).hide();

            var confirm = SceneDialog.confirm(shell, "Delete?", "The arm", () -> results.add("ok"));
            ((Button) confirm.getDialogPane().lookupButton(ButtonType.OK)).fire();
            SceneDialog.confirm(shell, "Delete?", "The arm", () -> results.add("ok")).hide();

            var choice = SceneDialog.choose(shell, "Mode", List.of("Position", "Velocity"), results::add);
            var types = choice.getDialogPane().getButtonTypes();
            ((Button) choice.getDialogPane().lookupButton(types.get(1))).fire();
            SceneDialog.choose(shell, "Mode", List.of("Position", "Velocity"), results::add).hide();

            assertEquals(List.of("Left arm", "ok", 1), results);
        });
    }

    // hide() closes the dialog like back, with the type of the cancel button. It also closes a dialog that is not
    // cancelable, which back and the scrim leave open.
    @FxTest
    public void hideClosesWithTheCancelButton() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            var results = new ArrayList<ButtonType>();

            var dialog = new SceneDialog("Delete?", "The arm", ButtonType.OK, ButtonType.CANCEL);
            dialog.show(shell, results::add);
            dialog.hide();
            assertFalse(dialog.isShowing());
            assertNull(dialog.getParent());

            var kept = new SceneDialog("Delete?", "The arm", ButtonType.OK, ButtonType.CANCEL);
            kept.setCancelable(false);
            kept.show(shell, results::add);
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            assertTrue(shell.back(), "consumed");
            var scrim = kept.lookup(".scrim");
            scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_PRESSED));
            scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_RELEASED));
            assertTrue(kept.isShowing(), "not cancelable");
            assertEquals(List.of(ButtonType.CANCEL), results);
            kept.hide();
            assertNull(kept.getParent());

            assertEquals(List.of(ButtonType.CANCEL, ButtonType.CANCEL), results);
        });
    }

    // A spinner beside the text at the width of a dialog, as in ProgressDialog on Android. Back and the scrim leave it
    // open.
    @FxTest
    public void progressStaysUntilTheAppClosesIt() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = new Shell();
                var scene = new Scene(new MobileRoot(shell), 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);

                var dialog = SceneDialog.showProgress(shell, "Updating firmware");
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                var pane = dialog.getDialogPane();
                assertTrue(pane.getButtonTypes().isEmpty());
                assertTrue(pane.getWidth() >= 200 && pane.getWidth() <= 560, platform + " at " + pane.getWidth());
                assertTrue(pane.getHeight() >= 40 && pane.getHeight() <= 300, platform + " at " + pane.getHeight());
                var indicator = (ProgressIndicator) pane.lookup(".progress-indicator");
                assertTrue(indicator.isIndeterminate());
                assertTrue(indicator.getWidth() > 0, platform.name());

                assertTrue(shell.back(), "takes the back");
                var scrim = dialog.lookup(".scrim");
                scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_PRESSED));
                scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_RELEASED));
                assertTrue(dialog.isShowing(), platform + " stays");
                dialog.hide();
                assertNull(dialog.getParent(), platform.name());
            });
        }
    }

    // DialogPane measures its button bar and its content label even when they are empty
    @FxTest
    public void emptyPartsTakeNoHeight() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = new Shell();
                var root = new MobileRoot(shell);
                var scene = new Scene(root, 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);

                var withButtons = new SceneDialog("Update", "Updating firmware", ButtonType.OK);
                withButtons.show(shell);
                root.applyCss();
                root.layout();
                double height = withButtons.getDialogPane().getHeight();
                double bar = withButtons.getDialogPane().lookup(".button-bar").getLayoutBounds().getHeight();
                withButtons.hide();
                var withoutButtons = new SceneDialog("Update", "Updating firmware");
                withoutButtons.show(shell);
                root.applyCss();
                root.layout();
                assertTrue(bar > 0, platform.name());
                assertEquals(height - bar, withoutButtons.getDialogPane().getHeight(), 0.5, platform + " without the bar");
                withoutButtons.getDialogPane().setExpandableContent(new Label("Log"));
                root.applyCss();
                root.layout();
                assertTrue(withoutButtons.getDialogPane().lookup(".button-bar").getLayoutBounds().getHeight() > 0,
                        platform + " the bar with Show Details");
                withoutButtons.hide();

                var titleOnly = SceneDialog.confirm(shell, "Delete?", null, () -> {});
                root.applyCss();
                root.layout();
                var pane = titleOnly.getDialogPane();
                double parts = pane.lookup(".header-panel").getLayoutBounds().getHeight()
                        + pane.lookup(".button-bar").getLayoutBounds().getHeight();
                assertEquals(pane.snappedTopInset() + parts + pane.snappedBottomInset(), pane.getHeight(), 0.5,
                        platform + " without a message");
                titleOnly.hide();
            });
        }
    }

    // Material's single-choice dialog: the current one checked, a tap on another choice closes the dialog with that
    // choice
    @FxTest
    public void chooseWithASelectionShowsRadioButtons() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            var results = new ArrayList<Integer>();

            var choice = SceneDialog.choose(shell, "Mode", List.of("Position", "Velocity", "Effort"), 1, results::add);
            var radios = choice.lookupAll(".radio-button").stream().map(RadioButton.class::cast).toList();
            assertEquals(List.of(false, true, false), radios.stream().map(RadioButton::isSelected).toList());
            assertEquals(List.of(ButtonType.CANCEL), choice.getDialogPane().getButtonTypes());
            radios.get(2).fire();
            assertNull(choice.getParent(), "closed by the tap");
            SceneDialog.choose(shell, "Mode", List.of("Position", "Velocity"), 0, results::add).hide();

            assertEquals(List.of(2), results);
        });
    }

    // the inside of the ring is opaque, in the color of the page or the dialog behind it
    @FxTest
    public void radioInsideTakesTheColorBehindIt() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var onPage = new RadioButton("Page");
            var root = new MobileRoot(new VBox(onPage));
            var scene = new Scene(root, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);

            var choice = SceneDialog.choose(onPage, "Mode", List.of("Position", "Velocity"), 0, index -> {});
            root.applyCss();
            assertEquals(fill(root), fill(onPage.lookup(".radio")), "the page's");
            assertEquals(fill(choice.getDialogPane()), fill(choice.lookup(".radio-button").lookup(".radio")), "the dialog's");
            choice.hide();
        });
    }

    // the default value of a TextInputDialog, in a field that has the focus as in UIAlertController
    @FxTest
    public void promptStartsWithItsValue() throws Exception {
        var host = FxTestToolkit.runAndWait(() -> new MobileRoot());
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(host);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return created;
        }, 393, 700);
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var results = new ArrayList<String>();
            var prompt = SceneDialog.prompt(host, "Rename", "The arm's new name", "Left arm", results::add);
            var field = (TextField) prompt.lookup(".text-field");
            assertEquals("Left arm", field.getText());
            assertSame(field, scene.getFocusOwner());
            assertEquals("Left arm", field.getSelectedText(), "selected as a focused field's text, typing replaces it");
            ((Button) prompt.getDialogPane().lookupButton(ButtonType.OK)).fire();
            SceneDialog.prompt(host, "Rename", null, null, results::add).hide();
            assertEquals(List.of("Left arm"), results);
        });
    }

    // the same layout as the prompt but with a PasswordField, like the secure text field of UIAlertController
    @FxTest
    public void promptPasswordConcealsItsField() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            var results = new ArrayList<String>();

            var prompt = SceneDialog.promptPassword(shell, "Sign in", "The robot's password", results::add);
            var fields = prompt.lookupAll(".text-field");
            assertEquals(1, fields.size());
            var field = fields.iterator().next();
            assertInstanceOf(PasswordField.class, field);
            assertTrue(field.getParent().getStyleClass().contains("alert-fields"));
            ((PasswordField) field).setText("secret");
            ((Button) prompt.getDialogPane().lookupButton(ButtonType.OK)).fire();
            SceneDialog.promptPassword(shell, "Sign in", null, results::add).hide();
            assertEquals(List.of("secret"), results);
        });
    }

    // The two text fields of UIAlertController on iOS 27 are 48 pt high, 16.3 pt from the sides of the card, and
    // stacked without a gap. They look like one filled block with round outer corners and no outline. The 1 pt line
    // between them belongs to the upper field and has the same inset as its 17 pt text.
    @FxTest
    public void iosAlertFieldsAsOneBlock() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var host = new MobileRoot();
            host.setMinHeight(400);
            var scene = new Scene(new VBox(host), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            var user = new TextField();
            var password = new PasswordField();
            var fields = new VBox(user, password);
            fields.getStyleClass().add("alert-fields");
            var pane = new DialogPane();
            pane.setHeaderText("Sign in");
            pane.setContent(fields);
            pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            shown(new SceneDialog(pane), host);
            scene.getRoot().applyCss();
            scene.getRoot().layout();

            for (var field : List.of(user, password)) {
                assertEquals(48, field.getHeight(), field.getClass().getSimpleName());
                assertEquals(16, sceneX(field) - sceneX(pane), 0.5, field.getClass().getSimpleName());
            }
            assertEquals(sceneY(user) + user.getHeight(), sceneY(password), "no gap");
            var top = user.getBackground().getFills().get(0).getRadii();
            var bottom = password.getBackground().getFills().get(0).getRadii();
            assertEquals(23, top.getTopLeftHorizontalRadius(), "the upper's corners");
            assertEquals(0, top.getBottomLeftHorizontalRadius(), "the upper's corners");
            assertEquals(0, bottom.getTopLeftHorizontalRadius(), "the lower's corners");
            assertEquals(23, bottom.getBottomLeftHorizontalRadius(), "the lower's corners");
            assertEquals(Insets.EMPTY, user.getBackground().getFills().get(0).getInsets(), "filled, no outline");
            var line = user.getBackground().getFills().get(1).getInsets();
            assertEquals(47, line.getTop(), 0.01, "the line along the upper's bottom");
            assertEquals(44 / 3.0, line.getLeft(), 0.01);
            assertEquals(44 / 3.0, line.getRight(), 0.01);
            assertEquals(1, password.getBackground().getFills().size(), "no line below the last");
            assertTrue(user.getBorder() == null || user.getBorder().isEmpty(), "no outline");
            for (var field : List.of(user, password)) {
                assertEquals(44 / 3.0, field.getPadding().getLeft(), 0.01, "the text at the line's inset");
                assertEquals(17, field.getFont().getSize(), field.getClass().getSimpleName());
            }
        });
    }

    // the secure prompt with a placeholder as in UIAlertController and button titles as in UIAlertAction
    @FxTest
    public void promptPasswordWithItsPlaceholderAndLabels() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            var results = new ArrayList<String>();

            var prompt = SceneDialog.promptPassword(shell, "Delete account", "Your password", "Password", "Continue", null,
                    results::add);
            var field = (PasswordField) prompt.lookup(".text-field");
            assertEquals("Password", field.getPromptText());
            var types = prompt.getDialogPane().getButtonTypes();
            var action = (Button) prompt.getDialogPane().lookupButton(types.get(0));
            assertEquals("Continue", action.getText());
            assertEquals(ButtonType.CANCEL, types.get(1));
            field.setText("secret");
            action.fire();

            var keep = SceneDialog.promptPassword(shell, "Delete account", null, null, "Continue", "Keep", results::add);
            var keepTypes = keep.getDialogPane().getButtonTypes();
            assertEquals("Keep", ((Button) keep.getDialogPane().lookupButton(keepTypes.get(1))).getText());
            keep.hide();
            assertEquals(List.of("secret"), results);
        });
    }

    // the labels and the destructive style of UIAlertAction, which leaves the preferred action to the cancel button
    @FxTest
    public void confirmWithItsLabelsAndADestructiveAction() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            var results = new ArrayList<String>();

            var delete = SceneDialog.confirm(shell, "Delete?", "The arm", "Delete", "Keep", () -> results.add("delete"),
                    ActionStyle.DESTRUCTIVE);
            var types = delete.getDialogPane().getButtonTypes();
            var action = (Button) delete.getDialogPane().lookupButton(types.get(0));
            var keep = (Button) delete.getDialogPane().lookupButton(types.get(1));
            assertEquals("Delete", action.getText());
            assertEquals("Keep", keep.getText());
            assertTrue(action.getStyleClass().contains("destructive"));
            assertFalse(action.isDefaultButton());
            assertTrue(keep.isDefaultButton(), "Enter keeps it");
            MobileRoot.of(shell).applyCss();
            assertFalse(keep.getFont().getStyle().contains("Bold"), "UIKit bolds neither");
            action.fire();
            assertNull(delete.getParent());
            SceneDialog.confirm(shell, "Delete?", "The arm", "Delete", "Keep", () -> results.add("delete"),
                    ActionStyle.DESTRUCTIVE).hide();

            var save = SceneDialog.confirm(shell, "Save?", "The arm", "Save", null, () -> results.add("save"));
            var saveTypes = save.getDialogPane().getButtonTypes();
            assertEquals(ButtonType.CANCEL, saveTypes.get(1));
            var saveButton = (Button) save.getDialogPane().lookupButton(saveTypes.get(0));
            assertFalse(saveButton.getStyleClass().contains("destructive"));
            assertTrue(saveButton.isDefaultButton());
            MobileRoot.of(shell).applyCss();
            assertTrue(saveButton.getFont().getStyle().contains("Bold"), "the preferred action");
            assertFalse(((Button) save.getDialogPane().lookupButton(saveTypes.get(1))).isDefaultButton());
            saveButton.fire();

            assertEquals(List.of("delete", "save"), results);
        });
    }

    @FxTest
    public void messageCallsBackWithItsResult() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            var results = new ArrayList<ButtonType>();

            var saved = SceneDialog.alert(shell, null, "Saved", results::add);
            assertEquals(List.of(ButtonType.OK), saved.getDialogPane().getButtonTypes());
            ((Button) saved.getDialogPane().lookupButton(ButtonType.OK)).fire();
            var delete = SceneDialog.alert(shell, "Delete?", "The arm", results::add, ButtonType.YES, ButtonType.NO);
            ((Button) delete.getDialogPane().lookupButton(ButtonType.YES)).fire();
            SceneDialog.alert(shell, "Delete?", "The arm", results::add, ButtonType.OK, ButtonType.CANCEL);
            assertTrue(shell.back());

            assertEquals(List.of(ButtonType.OK, ButtonType.YES, ButtonType.CANCEL), results);
        });
    }

    // Like the other static methods that take a node, it shows the dialog at once. Without buttons it uses OK.
    @FxTest
    public void alertShowsAtOnce() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            var saved = SceneDialog.alert(shell, null, "Saved");
            assertTrue(saved.isShowing());
            assertEquals(List.of(ButtonType.OK), saved.getDialogPane().getButtonTypes());
            ((Button) saved.getDialogPane().lookupButton(ButtonType.OK)).fire();
            assertNull(saved.getParent());
            var delete = SceneDialog.alert(shell, "Delete?", "The arm", ButtonType.YES, ButtonType.NO);
            assertTrue(delete.isShowing());
            assertEquals(List.of(ButtonType.YES, ButtonType.NO), delete.getDialogPane().getButtonTypes());
        });
    }

    // builds the dialog without showing it, same as the constructor of Alert
    @FxTest
    public void constructorBuildsThePane() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var dialog = new SceneDialog("Delete?", "The arm", ButtonType.YES, ButtonType.NO);
            var pane = dialog.getDialogPane();
            assertEquals("Delete?", pane.getHeaderText());
            assertEquals("The arm", pane.getContentText());
            assertEquals(List.of(ButtonType.YES, ButtonType.NO), pane.getButtonTypes());
            assertNotNull(pane.lookupButton(ButtonType.YES));
            assertFalse(dialog.isShowing());
        });
    }

    @FxTest
    public void androidEndsInTextButtonsTheConfirmingOneLast() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var inline = new DialogPane();
                inline.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
                var ordered = new DialogPane();
                ordered.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
                ((ButtonBar) ordered.lookup(".button-bar")).setButtonOrder("OC");
                var dialog = new SceneDialog("Save?", "The arm", ButtonType.YES, ButtonType.CANCEL, ButtonType.NO);
                var host = new MobileRoot();
                host.setMinHeight(300);
                var root = new VBox(inline, ordered, host);
                var scene = new Scene(root, 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                dialog.show(host, result -> {
                });
                // the first pass creates the skins
                root.applyCss();
                root.applyCss();
                root.layout();

                var ok = inline.lookupButton(ButtonType.OK);
                var cancel = inline.lookupButton(ButtonType.CANCEL);
                assertTrue(sceneX(cancel) < sceneX(ok), platform + " the confirming action last");
                if (platform.isIos()) {
                    assertEquals(new ButtonBar().getButtonOrder(), ((ButtonBar) inline.lookup(".button-bar")).getButtonOrder(), "the bar's own");
                    assertNotEquals(fill(ok), fill(cancel), "the preferred action filled, Cancel on the plain capsule");
                } else {
                    assertEquals(fill(cancel), fill(ok), "both text buttons");
                    var pane = dialog.getDialogPane();
                    assertTrue(sceneX(pane.lookupButton(ButtonType.CANCEL)) < sceneX(pane.lookupButton(ButtonType.NO)));
                    assertTrue(sceneX(pane.lookupButton(ButtonType.NO)) < sceneX(pane.lookupButton(ButtonType.YES)));
                    assertEquals(fill(pane.lookupButton(ButtonType.NO)), fill(pane.lookupButton(ButtonType.YES)));
                }
                assertTrue(sceneX(ordered.lookupButton(ButtonType.OK)) < sceneX(ordered.lookupButton(ButtonType.CANCEL)),
                        platform.name() + " keeps the app's order");
            });
        }
    }

    @FxTest
    public void androidButtonsHugTheirLabelsAtTheTrailingEdge() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var dialog = new SceneDialog("Save?", "The arm", ButtonType.OK, ButtonType.CANCEL);
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                dialog.show(host, result -> {
                });
                // the first pass creates the skins
                host.applyCss();
                host.applyCss();
                host.layout();

                var pane = dialog.getDialogPane();
                var bar = (ButtonBar) pane.lookup(".button-bar");
                var ok = (Button) pane.lookupButton(ButtonType.OK);
                var cancel = (Button) pane.lookupButton(ButtonType.CANCEL);
                if (platform.isIos()) {
                    assertEquals(ok.getWidth(), cancel.getWidth(), "as before");
                    return;
                }
                assertEquals(MaterialButtonBarSkin.BUTTON_MIN_WIDTH, ok.getWidth(), "Material's least width");
                assertEquals(cancel.prefWidth(-1), cancel.getWidth(), 1, "its label and padding");
                assertTrue(cancel.getWidth() > ok.getWidth(), cancel.getWidth() + " > " + ok.getWidth());
                double paneEnd = Nodes.getSceneBounds(pane).getMaxX();
                assertEquals(24, paneEnd - Nodes.getSceneBounds(ok).getMaxX(), "from the card's edge");
                assertEquals(MaterialButtonBarSkin.BUTTON_SPACING, sceneX(ok) - sceneX(cancel) - cancel.getWidth(), "between them");

                // another skin gets the bar as ButtonBar had it
                double minWidth = new ButtonBar().getButtonMinWidth();
                bar.setSkin(new ButtonBarSkin(bar));
                assertTrue(ButtonBar.isButtonUniformSize(ok));
                assertEquals(minWidth, bar.getButtonMinWidth());
                host.layout();
                assertEquals(ok.getWidth(), cancel.getWidth());
            });
        }
    }

    // The sampler can switch the platform at runtime. Each skin replaces the button row of the other one, and the
    // buttons in the Material row are still as wide as their labels, with the spacing of Material.
    @FxTest
    public void buttonBarSkinsReplaceEachOthersRow() throws Exception {
        for (MobileOs first : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var dialog = new SceneDialog("Save?", "The arm", ButtonType.OK, ButtonType.CANCEL);
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(first));
                scene.getPreferences().setReducedMotion(true);
                dialog.show(host, result -> {
                });
                host.applyCss();
                host.applyCss();
                host.layout();

                var pane = dialog.getDialogPane();
                var bar = (ButtonBar) pane.lookup(".button-bar");
                var ok = (Button) pane.lookupButton(ButtonType.OK);
                var cancel = (Button) pane.lookupButton(ButtonType.CANCEL);
                var second = first.isIos() ? MobileOs.ANDROID : MobileOs.IOS;
                for (MobileOs platform : new MobileOs[]{second, first, second}) {
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    host.applyCss();
                    host.layout();
                    String at = first + " to " + platform;
                    assertEquals(1, bar.getChildrenUnmodifiable().size(), at + " " + bar.getChildrenUnmodifiable());
                    if (platform.isAndroid()) {
                        assertInstanceOf(MaterialButtonBarSkin.class, bar.getSkin(), at);
                        assertEquals(cancel.prefWidth(-1), cancel.getWidth(), 1, at + " its label and padding");
                        assertEquals(MaterialButtonBarSkin.BUTTON_SPACING, sceneX(ok) - sceneX(cancel) - cancel.getWidth(), at + " between them");
                    } else {
                        assertInstanceOf(CupertinoButtonBarSkin.class, bar.getSkin(), at);
                        assertEquals(ok.getWidth(), cancel.getWidth(), at + " side by side");
                    }
                }
            });
        }
    }

    // AlertDialog in Compose puts its buttons in a FlowRow. If they do not fit side by side, they are stacked with the
    // confirming button on top. Each row ends at the trailing edge, and there is no gap between the 48 dp targets.
    @FxTest
    public void androidButtonsStackWhenTheyDoNotFit() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var keep = new ButtonType("Keep editing the arm's settings", ButtonBar.ButtonData.CANCEL_CLOSE);
            var discard = new ButtonType("Discard all of the changes", ButtonBar.ButtonData.OK_DONE);
            var dialog = new SceneDialog("Discard?", "The arm", discard, keep);
            var host = new MobileRoot();
            var scene = new Scene(host, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            dialog.show(host, result -> {
            });
            for (int i = 0; i < 3; i++) {
                host.applyCss();
                host.layout();
            }
            var pane = dialog.getDialogPane();
            var bar = (ButtonBar) pane.lookup(".button-bar");
            var confirm = (Button) pane.lookupButton(discard);
            var dismiss = (Button) pane.lookupButton(keep);
            assertTrue(confirm.prefWidth(-1) + dismiss.prefWidth(-1) + MaterialButtonBarSkin.BUTTON_SPACING > bar.getWidth(),
                    "too wide for one row: " + confirm.prefWidth(-1) + " " + dismiss.prefWidth(-1) + " " + bar.getWidth());
            assertEquals(confirm.prefWidth(-1), confirm.getWidth(), 1, "its whole label");
            double end = Nodes.getSceneBounds(confirm).getMaxX();
            assertEquals(end, Nodes.getSceneBounds(dismiss).getMaxX(), 0.5, "both at the trailing edge");
            assertTrue(sceneY(confirm) < sceneY(dismiss), "the confirming one on top");
            assertEquals(48, dismiss.getHeight(), "its whole target");
            // 8 dp between the shapes of the buttons as in Compose, and the rest of the 48 dp belongs to the targets
            var top = confirm.getBackground().getFills().getLast().getInsets();
            var bottom = dismiss.getBackground().getFills().getLast().getInsets();
            assertEquals(8, sceneY(dismiss) + bottom.getTop() - (sceneY(confirm) + confirm.getHeight() - top.getBottom()), 0.5,
                    "between the shapes");
            var barBounds = Nodes.getSceneBounds(bar);
            assertTrue(barBounds.getMaxY() >= Nodes.getSceneBounds(dismiss).getMaxY() - 0.5,
                    "the bar grew for both");
            assertTrue(Nodes.getSceneBounds(pane).getMaxY() >= barBounds.getMaxY() - 0.5, "inside the card");
        });
    }

    // The padding of the row and the gap from the button order leave less room for the buttons than the width of the
    // bar. The two actions of the sampler still show their whole labels in cards of 280 to 312 dp, also on two rows,
    // which end 24 dp from the trailing edge of the card as in Compose. OK and Cancel stay side by side in the
    // narrowest card.
    @FxTest
    public void androidButtonsKeepTheirLabels() throws Exception {
        for (double hostWidth = 320; hostWidth <= 440; hostWidth += 8) {
            var delete = new ButtonType("Delete all downloaded files", ButtonBar.ButtonData.OK_DONE);
            var pane = showAndroid(() -> new SceneDialog("Long actions", "Two that do not fit side by side.", delete,
                    ButtonType.CANCEL), hostWidth);
            for (var type : List.of(delete, ButtonType.CANCEL)) {
                var button = (Button) pane.lookupButton(type);
                assertEquals(button.prefWidth(-1), button.getWidth(), 1, hostWidth + ": " + button.getText());
            }
            var confirm = pane.lookupButton(delete);
            assertEquals(Nodes.getSceneBounds(pane).getMaxX() - 24,
                    Nodes.getSceneBounds(confirm).getMaxX(), 1, hostWidth + ": at the trailing edge");
        }
        var pane = showAndroid(() -> new SceneDialog("Delete?", "The arm", ButtonType.OK, ButtonType.CANCEL), 320);
        assertEquals(sceneY(pane.lookupButton(ButtonType.OK)), sceneY(pane.lookupButton(ButtonType.CANCEL)), "side by side");
    }

    private static DialogPane showAndroid(Supplier<SceneDialog> dialogs, double hostWidth) throws Exception {
        return FxTestToolkit.runAndWait(() -> {
            var host = new MobileRoot();
            var scene = new Scene(host, hostWidth, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            // laid out before it shows, as on a page
            host.applyCss();
            host.layout();
            var dialog = dialogs.get();
            dialog.show(host, result -> {
            });
            for (int i = 0; i < 3; i++) {
                host.applyCss();
                host.layout();
            }
            return dialog.getDialogPane();
        });
    }

    // UIAlertController of iOS 27 (gallery-Present-03.txt and -04.txt): 320 pt with a radius of 34, the title 22 pt
    // below the top and 30 pt from the sides, the actions as capsules of 48 pt 16 pt from the sides and the bottom
    @FxTest
    public void iosCardAsUIAlertController() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var two = new MobileRoot();
            var three = new MobileRoot();
            var adapted = new MobileRoot();
            var narrow = new MobileRoot();
            narrow.setMaxWidth(336);
            var inline = new DialogPane();
            inline.setHeaderText("A dialog");
            inline.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            var hosts = List.of(two, three, adapted, narrow);
            hosts.forEach(host -> host.setMinHeight(300));
            var root = new VBox(two, three, adapted, narrow, inline);
            var scene = new Scene(root, 393, 1500);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);

            var delete = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
            var keep = new ButtonType("Keep a copy");
            var pane = shown(new SceneDialog("A dialog", "Its content.", ButtonType.OK, ButtonType.CANCEL), two);
            var stacked = shown(new SceneDialog("Delete the arm?", "Three actions stack.", delete, keep, ButtonType.CANCEL), three);
            var alert = new Alert(Alert.AlertType.CONFIRMATION, "Its content.");
            alert.setHeaderText("A dialog");
            SceneDialog.show(adapted, alert, result -> {
            });
            var squeezed = shown(new SceneDialog("A dialog", "In a narrow host.", ButtonType.OK), narrow);
            // the first pass creates the skins
            root.applyCss();
            root.applyCss();
            root.layout();

            assertEquals(320, pane.getWidth());
            assertEquals(34, pane.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius(), "the card's corners");
            assertEquals(336 - 2 * 16, squeezed.getWidth(), "the host's width less its margins");
            var title = (Label) pane.lookup(".header-panel > .label");
            var message = (Label) pane.lookup(".content");
            var text = message.lookup(".text");
            assertEquals(17, title.getFont().getSize());
            assertTrue(title.getFont().getStyle().contains("Bold"), title.getFont().getStyle());
            assertEquals(15, message.getFont().getSize());
            assertEquals("Regular", message.getFont().getStyle());
            assertEquals(30, sceneX(title) - sceneX(pane), "title");
            assertEquals(30, sceneX(text) - sceneX(pane), 0.5, "message");
            assertEquals(22, sceneY(title) - sceneY(pane), "above the title");
            // 7.67 and 20.33 pt in the pixels of the phone, rounded to whole pixels here
            assertEquals(7.67, sceneY(text) - sceneY(title) - title.getHeight(), 1, "between title and message");

            // two side by side, Cancel first
            var cancel = (Button) pane.lookupButton(ButtonType.CANCEL);
            var ok = (Button) pane.lookupButton(ButtonType.OK);
            assertEquals(20.33, sceneY(cancel) - sceneY(message) - message.getHeight(), 1, "between message and actions");
            assertEquals(16, sceneX(cancel) - sceneX(pane), "from the card's side");
            assertEquals(8, sceneX(ok) - sceneX(cancel) - cancel.getWidth(), "between them");
            for (Button button : List.of(cancel, ok)) {
                assertEquals(140, button.getWidth(), button.getText());
                assertCapsule(button);
                assertEquals(sceneY(pane) + pane.getHeight() - 16, sceneY(button) + button.getHeight(), button.getText() + " above the card's bottom");
            }
            for (ButtonType type : List.of(ButtonType.CANCEL, ButtonType.OK)) {
                var button = (Button) alert.getDialogPane().lookupButton(type);
                var twin = (Button) pane.lookupButton(type);
                assertEquals(twin.getBoundsInParent(), button.getBoundsInParent(), "an Alert's " + button.getText());
                assertCapsule(button);
            }

            // three stacked in the order that the app set, with Cancel last
            double y = sceneY(stacked.lookup(".button-bar > .container")) + 20.33;
            for (ButtonType type : List.of(delete, keep, ButtonType.CANCEL)) {
                var button = (Button) stacked.lookupButton(type);
                assertEquals(16, sceneX(button) - sceneX(stacked), button.getText());
                assertEquals(288, button.getWidth(), button.getText());
                assertEquals(y, sceneY(button), 1, button.getText());
                assertCapsule(button);
                y += 48 + 8;
            }
            assertEquals(pane.getHeight() + 2 * (48 + 8), stacked.getHeight(), "two more rows");
            stacked.getButtonTypes().setAll(ButtonType.YES, ButtonType.CANCEL, ButtonType.NO);
            root.applyCss();
            root.layout();
            assertTrue(sceneY(stacked.lookupButton(ButtonType.YES)) < sceneY(stacked.lookupButton(ButtonType.NO)), "No after Yes");
            assertTrue(sceneY(stacked.lookupButton(ButtonType.NO)) < sceneY(stacked.lookupButton(ButtonType.CANCEL)), "Cancel last");
            assertEquals(288, ((Button) stacked.lookupButton(ButtonType.YES)).getWidth());

            // a plain DialogPane only has the title and the actions, since the card belongs to SceneDialog
            var inlineTitle = (Label) inline.lookup(".header-panel > .label");
            assertEquals(17, inlineTitle.getFont().getSize());
            assertTrue(inlineTitle.getFont().getStyle().contains("Bold"), inlineTitle.getFont().getStyle());
            var inlineCancel = (Button) inline.lookupButton(ButtonType.CANCEL);
            var inlineOk = (Button) inline.lookupButton(ButtonType.OK);
            assertEquals(8, sceneX(inlineOk) - sceneX(inlineCancel) - inlineCancel.getWidth(), "between them");
            assertEquals(inlineCancel.getWidth(), inlineOk.getWidth(), 1, "halves of the pane's width");
            assertCapsule(inlineCancel);
            assertCapsule(inlineOk);

            // another skin gets the buttons
            var bar = (ButtonBar) inline.lookup(".button-bar");
            bar.setSkin(new ButtonBarSkin(bar));
            root.layout();
            assertSame(bar, inlineOk.getParent().getParent());
            assertSame(bar, inlineCancel.getParent().getParent());
        });
    }

    // UIAlertController puts two actions side by side only while both titles fit their halves
    @FxTest
    public void iosStacksTwoActionsThatDoNotFitSideBySide() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var host = new MobileRoot();
            var longHost = new MobileRoot();
            var root = new VBox(host, longHost);
            List.of(host, longHost).forEach(each -> each.setMinHeight(400));
            var scene = new Scene(root, 393, 800);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            var deleteAll = new ButtonType("Delete all downloaded files", ButtonBar.ButtonData.OK_DONE);
            var pane = shown(new SceneDialog("Delete?", "The arm", ButtonType.OK, ButtonType.CANCEL), host);
            var wide = shown(new SceneDialog("Delete?", "The arm", deleteAll, ButtonType.CANCEL), longHost);
            root.applyCss();
            root.applyCss();
            root.layout();

            var ok = (Button) pane.lookupButton(ButtonType.OK);
            var cancel = (Button) pane.lookupButton(ButtonType.CANCEL);
            assertEquals(320, pane.getWidth());
            assertEquals(sceneY(cancel), sceneY(ok), "side by side");
            assertTrue(sceneX(cancel) < sceneX(ok));

            var confirm = (Button) wide.lookupButton(deleteAll);
            var dismiss = (Button) wide.lookupButton(ButtonType.CANCEL);
            assertTrue(confirm.prefWidth(-1) > (288 - 8) / 2.0, "wider than its half: " + confirm.prefWidth(-1));
            assertEquals(288, confirm.getWidth(), "over the bar's width");
            assertEquals(288, dismiss.getWidth());
            assertEquals(sceneY(confirm) + confirm.getHeight() + 8, sceneY(dismiss), 1, "Cancel last");
            assertEquals(sceneY(wide) + wide.getHeight() - 16, sceneY(dismiss) + dismiss.getHeight(), 1, "inside the card");

            ok.setText("Delete all downloaded files");
            root.layout();
            assertEquals(sceneY(ok) + ok.getHeight() + 8, sceneY(cancel), 1, "stacked once it does not fit");
            assertEquals(288, ok.getWidth());
            assertEquals(sceneY(pane) + pane.getHeight() - 16, sceneY(cancel) + cancel.getHeight(), 1, "inside the card");

            ok.setText("OK");
            root.layout();
            assertEquals(sceneY(cancel), sceneY(ok), "side by side again");
            assertEquals(140, ok.getWidth());
        });
    }

    // At a larger text size, an action that is wider than the bar wraps onto more lines in a taller bar, as in
    // AlertDialog in Compose. Otherwise its label would be cut off.
    @FxTest
    public void longActionWrapsAtALargerTextSize() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 700);
                scene.setUserAgentStylesheet(FontScaleStylesheet.of(platform, 1.3));
                scene.getPreferences().setReducedMotion(true);
                host.applyCss();
                host.layout();
                var dialog = SceneDialog.confirm(host, "Long actions", "Two that do not fit side by side.",
                        "Delete all downloaded files and the logs of each module", null, () -> {
                        }, ActionStyle.DESTRUCTIVE);
                for (int i = 0; i < 3; i++) {
                    host.applyCss();
                    host.layout();
                }
                var pane = dialog.getDialogPane();
                var delete = (Button) pane.lookup(".button.destructive");
                var cancel = (Button) pane.lookupButton(ButtonType.CANCEL);
                assertEquals(delete.getText(), ((Text) delete.lookup(".text")).getText(), platform + " whole");
                assertTrue(delete.getHeight() > cancel.getHeight(), platform + " on more lines: " + delete.getHeight());
                var bar = pane.lookup(".button-bar");
                for (var button : List.of(delete, cancel)) {
                    var bounds = Nodes.getSceneBounds(button);
                    assertTrue(Nodes.getSceneBounds(bar).contains(bounds), platform + " in the bar: " + button.getText());
                }
            });
        }
    }

    @FxTest
    public void dialogsAndAlertsWithoutHeaderBandAndIcon() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var own = new MobileRoot();
                var adapted = new MobileRoot();
                var marked = new MobileRoot();
                var root = new VBox(own, adapted, marked);
                root.getChildren().forEach(host -> ((MobileRoot) host).setMinHeight(300));
                var scene = new Scene(root, 393, 900);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);

                var message = new SceneDialog("Delete?", "The arm and its 3 modules", ButtonType.OK, ButtonType.CANCEL);
                message.show(own, result -> {
                });
                var alert = new Alert(Alert.AlertType.CONFIRMATION, "The arm and its 3 modules");
                alert.setHeaderText("Delete?");
                SceneDialog.show(adapted, alert, result -> {
                });
                var warning = new Alert(Alert.AlertType.WARNING, "The arm and its 3 modules");
                var mark = new Region();
                warning.setGraphic(mark);
                SceneDialog.show(marked, warning, result -> {
                });
                // the first pass creates the skins
                root.applyCss();
                root.applyCss();
                root.layout();

                var pane = alert.getDialogPane();
                var header = (Region) pane.lookup(".header-panel");
                var title = (Region) message.getDialogPane().lookup(".header-panel");
                assertNull(pane.getGraphic(), platform + " no desktop icon");
                assertFalse(hasFill(header), platform + " no band");
                assertEquals(title.getBoundsInParent(), header.getBoundsInParent(), platform + " where a SceneDialog has its title");
                assertEquals(message.getDialogPane().getHeight(), pane.getHeight(), platform.name());
                assertFalse(hasFill((Region) warning.getDialogPane().lookup(".header-panel")), platform + " no band");
                assertSame(mark, warning.getDialogPane().getGraphic(), platform + " the app's own");

                // a Dialog in a window keeps the padding of the header
                var stock = new Alert(Alert.AlertType.INFORMATION, "The arm and its 3 modules");
                var stockPane = stock.getDialogPane();
                stockPane.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                stock.show();
                stockPane.applyCss();
                var stockHeader = (Region) stockPane.lookup(".header-panel");
                assertNull(stockPane.getGraphic(), platform + " no desktop icon");
                assertFalse(hasFill(stockHeader), platform + " no band");
                assertTrue(stockHeader.getPadding().getLeft() > 0, platform + " off the window's edge");
                ((Button) stockPane.lookupButton(ButtonType.OK)).fire();
                assertFalse(stock.isShowing());
            });
        }
    }

    @FxTest
    public void messageShowsWholeAtAnyLength() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var own = new MobileRoot();
                var adapted = new MobileRoot();
                var root = new VBox(own, adapted);
                root.getChildren().forEach(host -> ((MobileRoot) host).setMinHeight(600));
                var scene = new Scene(root, 393, 1200);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                var message = new SceneDialog(null, "", ButtonType.OK);
                message.show(own, result -> {
                });
                var alert = new Alert(Alert.AlertType.ERROR, "");
                alert.setHeaderText(null);
                SceneDialog.show(adapted, alert, result -> {
                });
                // the first pass creates the skins
                root.applyCss();

                // word by word, so some lengths only wrap because of the padding of the pane
                var text = new StringBuilder();
                for (String word : LONG_MESSAGE.split(" ")) {
                    text.append(text.isEmpty() ? "" : " ").append(word);
                    for (DialogPane pane : List.of(message.getDialogPane(), alert.getDialogPane())) {
                        pane.setContentText(text.toString());
                        root.applyCss();
                        root.layout();
                        var content = (Label) pane.lookup(".content");
                        var shown = (Text) content.lookup(".text");
                        String at = platform + (pane == alert.getDialogPane() ? " alert" : " message") + " up to '" + word + "'";
                        assertFalse(content.isTextTruncated(), at);
                        double inset = platform.isIos() ? 30 : 8 + content.getFont().getSize();
                        assertEquals(inset, sceneX(shown) - sceneX(pane), 0.5, at + ", from the pane's edge");
                        assertEquals(text.toString(), shown.getText(), at);
                        assertTrue(content.getHeight() >= content.prefHeight(content.getWidth()), at + ": " + content.getHeight());
                    }
                }

                // the title, the header text of a Dialog, and the buttons keep their distance to the sides of the pane
                message.getDialogPane().setHeaderText("Update?");
                alert.setHeaderText("Update?");
                root.applyCss();
                root.layout();
                for (DialogPane pane : List.of(message.getDialogPane(), alert.getDialogPane())) {
                    String at = platform + (pane == alert.getDialogPane() ? " alert" : " message");
                    var title = pane.lookup(".header-panel > .label");
                    assertEquals(platform.isIos() ? 30 : 24, sceneX(title) - sceneX(pane), 0, at + " title");
                    assertEquals(platform.isIos() ? 22 : 24, sceneY(title) - sceneY(pane), 0, at + " title from the top");
                    if (platform.isAndroid()) {
                        var shown = pane.lookup(".content").lookup(".text");
                        assertEquals(sceneX(shown), sceneX(title), 0.5, at + " title over the content's text");
                    }
                    var bar = pane.lookup(".button-bar > .container");
                    double barInset = platform.isIos() ? 0 : 8;
                    assertEquals(barInset, sceneX(bar) - sceneX(pane), 0, at + " buttons");
                    assertEquals(pane.getWidth() - 2 * barInset, bar.getLayoutBounds().getWidth(), 0, at + " buttons");
                    assertFalse(((Label) pane.lookup(".content")).isTextTruncated(), at + " with a title");
                }
            });
        }
    }

    // a DialogPane that is placed in a page, so it does not get the header padding of a Dialog or a SceneDialog
    @FxTest
    public void plainPaneTitleOverItsContent() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var pane = new DialogPane();
                pane.setHeaderText("A dialog");
                pane.setContentText("Its content, with the buttons below.");
                pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
                var root = new VBox(pane);
                var scene = new Scene(root, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.applyCss();
                root.layout();

                var title = pane.lookup(".header-panel > .label");
                var shown = pane.lookup(".content").lookup(".text");
                assertTrue(sceneX(title) > sceneX(pane), platform + " off the pane's edge");
                assertEquals(sceneX(shown), sceneX(title), 0.5, platform + " title over the content's text");
                assertEquals(platform.isAndroid() ? 24 : 22, sceneY(title) - sceneY(pane), 0.5, platform + " the card's padding above the title");
                assertTrue(pane.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius() > 0, platform + " the card's corners");
            });
        }
    }

    @FxTest
    public void backWithoutCancelButton() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            var results = new ArrayList<ButtonType>();

            var dialog = new SceneDialog(null, "Saved", ButtonType.OK);
            dialog.show(shell, results::add);
            assertTrue(shell.back());
            assertNull(dialog.getParent());
            assertEquals(1, results.size());
            assertNull(results.get(0));

            dialog.setCancelable(false);
            dialog.show(shell, results::add);
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            assertTrue(shell.back(), "consumed");
            var scrim = dialog.lookup(".scrim");
            scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_PRESSED));
            scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_RELEASED));
            assertNotNull(dialog.getParent(), "stays");
            assertEquals(1, results.size());
            ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).fire();
            assertEquals(ButtonType.OK, results.get(1));
        });
    }

    @FxTest
    public void cancelsWithTheButtonADialogWould() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            var discard = new ButtonType("Discard", ButtonBar.ButtonData.NO);
            var keep = new ButtonType("Keep", ButtonBar.ButtonData.NO);
            assertEquals(ButtonType.CANCEL, canceled(shell, ButtonType.YES, ButtonType.NO, ButtonType.CANCEL), "Cancel before No");
            assertEquals(ButtonType.CANCEL, canceled(shell, ButtonType.CANCEL, ButtonType.NO, ButtonType.YES), "in any order");
            assertEquals(ButtonType.NO, canceled(shell, ButtonType.YES, ButtonType.NO), "No without a Cancel");
            assertEquals(keep, canceled(shell, ButtonType.YES, discard, keep), "the last of two like No");
            assertNull(canceled(shell, ButtonType.OK), "none");
        });
    }

    @FxTest
    public void showAgainWhileClosing() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new MobileRoot(shell));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 700);
        var results = new ArrayList<ButtonType>();
        var dialog = FxTestToolkit.runAndWait(() -> new SceneDialog(null, "Again?", ButtonType.OK, ButtonType.CANCEL));
        FxTestToolkit.runAndWait(() -> {
            dialog.show(shell, results::add);
            // shown again before the fade out of the close ended
            dialog.close(ButtonType.OK);
            dialog.show(shell, results::add);
            assertTrue(shell.back(), "back still reaches it");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> dialog.getParent() == null));
        assertEquals(List.of(ButtonType.CANCEL), FxTestToolkit.runAndWait(() -> List.copyOf(results)));
    }

    // for example, an error that comes up while the dialog of a delete action is closing
    @FxTest
    public void replacedWhileClosingKeepsItsChoice() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new MobileRoot(shell));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return scene;
        }, 393, 700);
        FxTestToolkit.runAndWait(() -> {
            var results = new ArrayList<ButtonType>();
            var delete = new SceneDialog("Delete?", "The arm", ButtonType.OK, ButtonType.CANCEL);
            delete.show(shell, results::add);
            delete.close(ButtonType.OK);
            assertNotNull(delete.current, "on its way out");
            new SceneDialog(null, "Connection lost", ButtonType.OK).show(shell, null);
            assertEquals(List.of(ButtonType.OK), results);

            var other = new SceneDialog(null, "Other", ButtonType.OK, ButtonType.CANCEL);
            other.show(shell, results::add);
            new SceneDialog(null, "Connection lost", ButtonType.OK).show(shell, null);
            assertEquals(Arrays.asList(ButtonType.OK, null), results, "no choice before it was replaced");
        });
    }

    // An app may keep its pane and show it in a new dialog each time. The closed dialogs must not set up its buttons
    // again.
    @FxTest
    public void closedDialogLeavesThePane() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.getPreferences().setReducedMotion(true);
            var actionsSet = new int[1];
            var pane = new DialogPane() {
                @Override
                protected Node createButton(ButtonType buttonType) {
                    var button = (Button) super.createButton(buttonType);
                    if (buttonType == ButtonType.NO) {
                        button.onActionProperty().addListener((obs, old, value) -> actionsSet[0]++);
                    }
                    return button;
                }
            };
            pane.setContentText("Again?");
            pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            for (int i = 0; i < 3; i++) {
                var dialog = new SceneDialog(pane);
                dialog.show(shell, null);
                dialog.close(ButtonType.OK);
            }
            var results = new ArrayList<ButtonType>();
            new SceneDialog(pane).show(shell, results::add);
            pane.getButtonTypes().add(ButtonType.NO);
            assertEquals(1, actionsSet[0], "by the dialog that shows");
            ((Button) pane.lookupButton(ButtonType.NO)).fire();
            assertEquals(List.of(ButtonType.NO), results, "a button added while it shows closes it");
        });
    }

    // As measured on the S20, MaterialAlertDialog uses different durations for the dim, the alpha, and the scale of the
    // card. The card is within 1 % of its size after 166 ms. On the way out the card and the dim leave together.
    @FxTest
    public void androidMovesAsMeasured() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var host = new MobileRoot();
            var scene = new Scene(host, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            var dialog = new SceneDialog("Delete?", "The arm and its 3 modules", ButtonType.OK, ButtonType.CANCEL);
            dialog.show(host, result -> {
            });
            var pane = dialog.getDialogPane();
            var scrim = dialog.lookup(".scrim");

            var in = (ParallelTransition) dialog.current;
            assertEquals(411, fade(in, scrim).getDuration().toMillis(), "the dim");
            assertSame(Interpolator.LINEAR, fade(in, scrim).getInterpolator(), "the dim");
            assertEquals(100, fade(in, pane).getDuration().toMillis(), "the card's alpha");
            var grow = in.getChildren().stream().filter(ScaleTransition.class::isInstance).map(ScaleTransition.class::cast)
                    .findFirst().orElseThrow();
            assertSame(pane, grow.getNode());
            assertEquals(0.86, grow.getFromX());
            assertEquals(0.86, grow.getFromY());
            assertEquals(1, grow.getToX());
            double after166 = 0.86 + 0.14 * grow.getInterpolator().interpolate(0.0, 1.0, 166 / grow.getDuration().toMillis());
            assertEquals(0.99, after166, 0.003, "the card's size 166 ms in");

            dialog.close(ButtonType.OK);
            var out = (ParallelTransition) dialog.current;
            assertEquals(157, fade(out, scrim).getDuration().toMillis(), "the dim leaves");
            assertEquals(157, fade(out, pane).getDuration().toMillis(), "the card leaves");
            assertEquals(2, out.getChildren().size(), "no scale on the way out");
            assertNotNull(dialog.getParent(), "until it has faded");
        });
    }

    // As measured on iOS 27, UIAlertController uses one spring(0.275, 1.0) for the dim, the alpha, and the scale from
    // 1.2. The dim and the alpha use the same spring on the way out.
    @FxTest
    public void iosMovesOnTheAlertSpring() throws Exception {
        var results = new ArrayList<ButtonType>();
        FxTestToolkit.runAndWait(() -> {
            var host = new MobileRoot();
            var scene = new Scene(host, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(false);
            var dialog = new SceneDialog("Delete?", "The arm and its 3 modules", ButtonType.OK, ButtonType.CANCEL);
            dialog.show(host, results::add);
            var pane = dialog.getDialogPane();
            var scrim = dialog.lookup(".scrim");
            // the fraction of the way after 0.1 s
            double shown = 1 + new Spring(0.275, 1.0).computeDisplacement(-1, 0, 0.1);

            var in = (SpringTransition) dialog.current;
            assertEquals(0, scrim.getOpacity());
            assertEquals(0, pane.getOpacity());
            assertEquals(1.2, pane.getScaleX());
            SpringTransitions.interpolate(in, 0.1 / in.getCycleDuration().toSeconds());
            assertEquals(shown, scrim.getOpacity(), 1E-9, "the dim");
            assertEquals(shown, pane.getOpacity(), 1E-9, "the alpha");
            assertEquals(1.2 - 0.2 * shown, pane.getScaleX(), 1E-9, "the scale");
            assertEquals(pane.getScaleX(), pane.getScaleY());
            SpringTransitions.interpolate(in, 1);
            assertEquals(1, pane.getOpacity());
            assertEquals(1, pane.getScaleX());

            dialog.close(ButtonType.OK);
            var out = (SpringTransition) dialog.current;
            SpringTransitions.interpolate(out, 0.1 / out.getCycleDuration().toSeconds());
            assertEquals(1 - shown, scrim.getOpacity(), 1E-9, "the dim leaves");
            assertEquals(1 - shown, pane.getOpacity(), 1E-9, "the alpha leaves");
            assertEquals(1, pane.getScaleX(), "no scale on the way out");
            assertNotNull(dialog.getParent(), "until it has faded");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !results.isEmpty()));
        assertEquals(List.of(ButtonType.OK), FxTestToolkit.runAndWait(() -> List.copyOf(results)));
    }

    // if the focused node leaves with the dialog, JavaFX focuses the first control of the scene in the next pulse
    @FxTest
    public void givesTheFocusBackHoweverItCloses() throws Exception {
        var first = FxTestToolkit.runAndWait(() -> new TextField());
        var opener = FxTestToolkit.runAndWait(() -> new Button("Delete"));
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        var scene = FxTestToolkit.showScene(() -> {
            // the root needs a height here, since a dialog on its layer does not give it one
            var root = new MobileRoot(shell);
            VBox.setVgrow(root, Priority.ALWAYS);
            var created = new Scene(new VBox(first, opener, root));
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 393, 700);
        // after the show, because a theme from another test class sets the scene preference when the scene shows
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
        FxTestToolkit.waitForEvents();

        assertFocusBack("a button", shell, opener, dialog -> ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).fire());
        assertFocusBack("hide()", shell, opener, SceneDialog::hide);
        assertFocusBack("back", shell, opener, dialog -> shell.back());
        assertFocusBack("the scrim", shell, opener, dialog -> {
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            var scrim = dialog.lookup(".scrim");
            scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_PRESSED));
            scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_RELEASED));
        });

        // a dialog that replaces another one takes over the node that gets the focus back
        FxTestToolkit.runAndWait(() -> {
            opener.requestFocus();
            shown(new SceneDialog(null, "Delete?", ButtonType.OK), shell);
            var second = new SceneDialog(null, "With its modules?", ButtonType.OK);
            assertSame(second.getDialogPane().lookupButton(ButtonType.OK), shown(second, shell).getScene().getFocusOwner());
            second.hide();
        });
        FxTestToolkit.waitForEvents();
        assertSame(opener, FxTestToolkit.runAndWait(scene::getFocusOwner), "after the second of two");

        // the same for a dialog that is shown again while it fades out
        FxTestToolkit.runAndWait(() -> {
            scene.getPreferences().setReducedMotion(false);
            opener.requestFocus();
            var dialog = new SceneDialog(null, "Again?", ButtonType.OK, ButtonType.CANCEL);
            shown(dialog, shell);
            dialog.close(ButtonType.OK);
            assertNotNull(dialog.getParent(), "fades out");
            shown(dialog, shell);
            scene.getPreferences().setReducedMotion(true);
            dialog.hide();
            assertNull(dialog.getParent());
        });
        FxTestToolkit.waitForEvents();
        assertSame(opener, FxTestToolkit.runAndWait(scene::getFocusOwner), "after it showed twice");
    }

    // in UIAlertController the first text field gets the focus with the alert, and in Compose the default button keeps
    // it
    @FxTest
    public void iosFocusesTheFirstTextField() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var host = FxTestToolkit.runAndWait(() -> new MobileRoot());
            var scene = FxTestToolkit.showScene(() -> {
                var created = new Scene(host);
                created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return created;
            }, 393, 700);
            FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var name = new TextField();
                var fields = new VBox(name, new TextField());
                fields.getStyleClass().add("alert-fields");
                var pane = new DialogPane();
                pane.setHeaderText("Rename");
                pane.setContent(fields);
                pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
                shown(new SceneDialog(pane), host);
                var ok = (Button) pane.lookupButton(ButtonType.OK);
                assertSame(platform.isIos() ? name : ok, scene.getFocusOwner(), platform.name());
                assertTrue(ok.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("default")));
                assertEquals(platform.isIos() ? "Bold" : "Regular", ok.getFont().getStyle(), platform + " the preferred action");
                assertEquals("Regular", ((Button) pane.lookupButton(ButtonType.CANCEL)).getFont().getStyle(), platform.name());
            });
        }
    }

    // the preferred action (preferredAction in UIAlertController) is the button that the app made default, whatever its
    // ButtonData is
    @FxTest
    public void appsDefaultButtonTakesTheFocus() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var host = FxTestToolkit.runAndWait(() -> new MobileRoot());
            var scene = FxTestToolkit.showScene(() -> {
                var created = new Scene(host);
                created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return created;
            }, 393, 700);
            FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var pane = new DialogPane();
                pane.setHeaderText("Discard changes?");
                pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
                var ok = (Button) pane.lookupButton(ButtonType.OK);
                var cancel = (Button) pane.lookupButton(ButtonType.CANCEL);
                ok.setDefaultButton(false);
                cancel.setDefaultButton(true);
                shown(new SceneDialog(pane), host);
                assertSame(cancel, scene.getFocusOwner(), platform.name());
                assertEquals(List.of(cancel), pane.lookupAll(".button").stream()
                        .filter(button -> button.getPseudoClassStates().stream()
                                .anyMatch(state -> state.getPseudoClassName().equals("default")))
                        .toList(), platform + " :default");
            });
        }
    }

    // an app may keep a closed dialog for the next show, so the dialog must not hold on to a node of the page
    @FxTest
    public void closedDialogForgetsTheNodeThatHadTheFocus() throws Exception {
        var opener = FxTestToolkit.runAndWait(() -> new Button("Delete"));
        var host = FxTestToolkit.runAndWait(() -> new MobileRoot());
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new VBox(opener, host));
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return created;
        }, 393, 700);
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            opener.requestFocus();
            var dialog = new SceneDialog(null, "Delete?", ButtonType.OK, ButtonType.CANCEL);
            shown(dialog, host);
            assertSame(opener, dialog.focusReturn.getFocusBefore(), "while it shows");
            dialog.close(ButtonType.OK);
            assertNull(dialog.getParent());
            assertSame(opener, scene.getFocusOwner(), "the focus is back");
            assertNull(dialog.focusReturn.getFocusBefore(), "closed by a button");

            shown(dialog, host);
            assertSame(opener, dialog.focusReturn.getFocusBefore(), "shown again");
            shown(new SceneDialog(null, "With its modules?", ButtonType.OK), host);
            assertNull(dialog.getParent());
            assertNull(dialog.focusReturn.getFocusBefore(), "replaced by another dialog");
        });
    }

    // The page as a phone scrolls it, with a text field as its first control
    @FxTest
    public void scrolledPageStaysAndItsFirstFieldGetsNoFocus() throws Exception {
        var first = FxTestToolkit.runAndWait(() -> new TextField());
        var opener = FxTestToolkit.runAndWait(() -> new Button("Delete"));
        var slot = FxTestToolkit.runAndWait(() -> new StackPane(opener));
        var host = FxTestToolkit.runAndWait(() -> new MobileRoot());
        // shown before its host is in a scene, so there is no focus to give back
        var sample = FxTestToolkit.runAndWait(() -> shown(new SceneDialog(null, "A sample", ButtonType.OK, ButtonType.CANCEL), host));
        var scroll = FxTestToolkit.runAndWait(() -> {
            var filler = new Region();
            filler.setMinHeight(1200);
            slot.setMinHeight(60);
            host.setMinHeight(300);
            var created = new ScrollPane(new VBox(first, filler, slot, host));
            created.setFitToWidth(true);
            return created;
        });
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new StackPane(scroll));
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return created;
        }, 393, 600);
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> scroll.setVvalue(1));
        FxTestToolkit.waitForEvents();

        // a press focuses the button that it closes with
        FxTestToolkit.runAndWait(() -> {
            var cancel = (Button) sample.lookupButton(ButtonType.CANCEL);
            cancel.requestFocus();
            cancel.fire();
        });
        assertStays("without a focus before", scroll, first, host);

        FxTestToolkit.runAndWait(() -> {
            opener.requestFocus();
            ((Button) shown(new SceneDialog(null, "Delete?", ButtonType.OK), host).lookupButton(ButtonType.OK)).fire();
        });
        assertStays("with the focus on a button", scroll, first, opener);

        // the page changed while the dialog was open
        FxTestToolkit.runAndWait(() -> {
            opener.requestFocus();
            var pane = shown(new SceneDialog(null, "Delete?", ButtonType.OK), host);
            opener.setDisable(true);
            ((Button) pane.lookupButton(ButtonType.OK)).fire();
        });
        assertStays("with the focus on a button that is disabled now", scroll, first, host);
        FxTestToolkit.runAndWait(() -> {
            opener.setDisable(false);
            opener.requestFocus();
            var pane = shown(new SceneDialog(null, "Delete?", ButtonType.OK), host);
            slot.getChildren().clear();
            ((Button) pane.lookupButton(ButtonType.OK)).fire();
        });
        assertStays("with the focus on a button that is gone now", scroll, first, host);
    }

    // After the pulse in which JavaFX looks for a focus owner
    private static void assertStays(String at, ScrollPane scroll, Node first, Node focused) {
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(1, scroll.getVvalue(), at + ", the page stays at its end");
            assertNotSame(first, scroll.getScene().getFocusOwner(), at + ", the page's first field");
            assertSame(focused, scroll.getScene().getFocusOwner(), at);
        });
    }

    // Shows a message and then an Alert while the opener has the focus, closes each and looks where the focus went
    private static void assertFocusBack(String how, Shell shell, Node opener, Consumer<SceneDialog> close) {
        for (boolean adapted : new boolean[]{false, true}) {
            String at = how + (adapted ? " of an Alert" : "");
            FxTestToolkit.runAndWait(() -> {
                opener.requestFocus();
                var dialog = adapted ? SceneDialog.show(shell, new Alert(Alert.AlertType.CONFIRMATION, "Delete?"), null)
                        : new SceneDialog(null, "Delete?", ButtonType.OK, ButtonType.CANCEL);
                if (!adapted) {
                    shown(dialog, shell);
                }
                assertSame(dialog.getDialogPane().lookupButton(ButtonType.OK), shell.getScene().getFocusOwner(), at + ", in the dialog");
                close.accept(dialog);
                assertNull(dialog.getParent(), at);
            });
            FxTestToolkit.waitForEvents();
            assertSame(opener, FxTestToolkit.runAndWait(() -> shell.getScene().getFocusOwner()), at);
        }
    }

    private static FadeTransition fade(ParallelTransition motion, Node node) {
        return motion.getChildren().stream()
                .filter(child -> child instanceof FadeTransition fade && fade.getNode() == node)
                .map(FadeTransition.class::cast)
                .findFirst()
                .orElseThrow();
    }

    // the type that back closes a SceneDialog with, after comparing it with the window of a Dialog with the same
    // buttons
    private static ButtonType canceled(Shell shell, ButtonType... buttons) {
        var results = new ArrayList<ButtonType>();
        new SceneDialog(null, "Save?", buttons).show(shell, results::add);
        assertTrue(shell.back());
        assertEquals(1, results.size());
        var stock = new Dialog<ButtonType>();
        stock.getDialogPane().getButtonTypes().addAll(buttons);
        stock.show();
        stock.close();
        assertFalse(stock.isShowing());
        assertEquals(stock.getResult(), results.get(0), "as JavaFX with " + List.of(buttons));
        return results.get(0);
    }

    private static DialogPane shown(SceneDialog dialog, Node host) {
        dialog.show(host, result -> {
        });
        return dialog.getDialogPane();
    }

    // 48 pt tall with a label of 17 pt, in bold for the preferred action and in the regular weight otherwise. The fill
    // covers the whole height with round ends.
    private static void assertCapsule(Button button) {
        assertEquals(48, button.getHeight(), button.getText());
        assertEquals(17, button.getFont().getSize(), button.getText());
        assertEquals(button.isDefaultButton() ? "Bold" : "Regular", button.getFont().getStyle(), button.getText());
        for (var fill : button.getBackground().getFills()) {
            assertEquals(0, fill.getInsets().getTop(), button.getText());
            assertTrue(fill.getRadii().getTopLeftHorizontalRadius() >= 24, button.getText() + " radius");
        }
    }

    private static double sceneX(Node node) {
        return Nodes.getSceneBounds(node).getMinX();
    }

    private static double sceneY(Node node) {
        return Nodes.getSceneBounds(node).getMinY();
    }

    private static Object fill(Node button) {
        var fills = ((Region) button).getBackground().getFills();
        return fills.get(fills.size() - 1).getFill();
    }

    private static boolean hasFill(Region region) {
        return region.getBackground() != null && region.getBackground().getFills().stream()
                .anyMatch(fill -> !Color.TRANSPARENT.equals(fill.getFill()));
    }

    private static final String LONG_MESSAGE = "The arm and its 3 modules need a firmware update before they can move again, "
            + "so do not unplug it while the lights blink or you will have to recover every single actuator by hand";

    // near the top left corner of the scrim, outside of the pane
    static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var scene = node.localToScene(5, 5);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}
