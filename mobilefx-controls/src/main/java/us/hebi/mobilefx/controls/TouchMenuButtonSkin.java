package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.css.CssMetaData;
import javafx.css.StyleOrigin;
import javafx.css.Styleable;
import javafx.css.StyleableProperty;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.scene.AccessibleAttribute;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.WindowEvent;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * MenuButton's and SplitMenuButton's own skin, with the label and the arrow button of the stock skins and the
 * phones' touch of {@link MenuTouch}. A SplitMenuButton's arrow gets that touch and its label stays a button. With a
 * {@link MobileRoot} above the button the menu shows in the scene ({@link SceneMenu}), otherwise in the stock
 * ContextMenu's window. The stock skins show that window from a private listener. Item accelerators and mnemonics
 * are desktop features and left out. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Reachable(condition = MenuButton.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class TouchMenuButtonSkin extends MotionSkin<MenuButton> {

    public TouchMenuButtonSkin(MenuButton control) {
        super(control);
        split = control instanceof SplitMenuButton;
        label = new ButtonLabel(control);
        arrow.getStyleClass().setAll("arrow");
        arrow.setMaxWidth(Region.USE_PREF_SIZE);
        arrow.setMaxHeight(Region.USE_PREF_SIZE);
        arrowButton.getStyleClass().setAll("arrow-button");
        arrowButton.getChildren().add(arrow);
        getChildren().addAll(label, arrowButton);

        popup.getItems().setAll(control.getItems());
        registerListChangeListener(control.getItems(), change -> popup.getItems().setAll(control.getItems()));
        registerChangeListener(control.showingProperty(), observable -> {
            if (control.isShowing()) {
                openMenu();
            } else {
                closeMenu();
            }
        });
        // such as a hardware keyboard's Tab away from the open menu
        registerChangeListener(control.focusedProperty(), observable -> {
            if (!control.isFocused() && control.isShowing()) {
                control.hide();
            }
        });
        // a tap beside the window or its Escape
        registerChangeListener(popup.showingProperty(), observable -> {
            if (!popup.isShowing() && control.isShowing()) {
                control.hide();
            }
        });
        popup.addEventHandler(WindowEvent.WINDOW_SHOWN, onPopupShown);

        touch = new MenuTouch(control, split ? arrowButton : control, motionProperty());
        control.addEventHandler(KeyEvent.KEY_PRESSED, onKeyed);
        control.addEventHandler(KeyEvent.KEY_RELEASED, onKeyed);
        if (split) {
            // the arrow is the only part that opens the menu
            arrowButton.addEventHandler(MouseEvent.ANY, Event::consume);
            control.addEventHandler(MouseEvent.MOUSE_PRESSED, onLabelPressed);
            control.addEventHandler(MouseEvent.MOUSE_RELEASED, onLabelReleased);
            control.addEventHandler(MouseEvent.MOUSE_ENTERED, onLabelEntered);
            control.addEventHandler(MouseEvent.MOUSE_EXITED, onLabelExited);
        } else {
            control.addEventHandler(ActionEvent.ACTION, onAction);
        }
    }

    @Override
    public void dispose() {
        var control = getSkinnable();
        if (control == null) {
            return;
        }
        touch.dispose();
        if (sceneMenu != null) {
            sceneMenu.close();
        }
        popup.removeEventHandler(WindowEvent.WINDOW_SHOWN, onPopupShown);
        popup.hide();
        popup.getItems().clear();
        label.dispose();
        control.removeEventHandler(KeyEvent.KEY_PRESSED, onKeyed);
        control.removeEventHandler(KeyEvent.KEY_RELEASED, onKeyed);
        control.removeEventHandler(MouseEvent.MOUSE_PRESSED, onLabelPressed);
        control.removeEventHandler(MouseEvent.MOUSE_RELEASED, onLabelReleased);
        control.removeEventHandler(MouseEvent.MOUSE_ENTERED, onLabelEntered);
        control.removeEventHandler(MouseEvent.MOUSE_EXITED, onLabelExited);
        control.removeEventHandler(ActionEvent.ACTION, onAction);
        super.dispose();
    }

    // In the scene on the root above the button, otherwise in the stock menu's window as the stock skins show it
    private void openMenu() {
        var button = getSkinnable();
        var root = MobileRoot.of(button);
        boolean inScene = root != null && !button.getItems().isEmpty();
        if (inScene) {
            if (sceneMenu == null) {
                sceneMenu = new SceneMenu(button, false, button::hide);
            }
            // UIMenu lies over its button. A SplitMenuButton's label is a button beside the arrow.
            sceneMenu.show(root, button.getItems(), -1, !split && getMotion().isIos());
        } else if (sceneMenu != null) {
            sceneMenu.close();
        }
        if (root != null) {
            popup.hide();
        } else if (!popup.isShowing()) {
            popup.show(button, button.getPopupSide(), 0, 0);
        }
        touch.setSceneMenu(inScene ? sceneMenu : null);
    }

    private void closeMenu() {
        var button = getSkinnable();
        if (sceneMenu != null) {
            sceneMenu.close();
        }
        popup.hide();
        touch.setSceneMenu(null);
        // the button fades back from its open look once the menu goes, as after a lift
        if (MobileTheme.getPlatform().isIos()) {
            button.pseudoClassStateChanged(ButtonTouch.RELEASED, true);
            MobileRoot.runAfterNextLayout(button, () -> button.pseudoClassStateChanged(ButtonTouch.RELEASED, false));
        }
    }

    // the rows in the window get the keys of a keyboard, like in the stock MenuButtonSkin
    private void onPopupShown() {
        if (!split && popup.getSkin() != null && popup.getSkin().getNode() != null) {
            popup.getSkin().getNode().requestFocus();
        }
    }

    // Space and Enter on a hardware keyboard open and close the menu at the press. On a SplitMenuButton they arm the
    // button and fire the action at the release, like the stock behaviors.
    private void onKeyEvent(KeyEvent event) {
        if (event.getCode() != KeyCode.SPACE && event.getCode() != KeyCode.ENTER) {
            return;
        }
        var button = getSkinnable();
        boolean pressed = event.getEventType() == KeyEvent.KEY_PRESSED;
        if (split && pressed) {
            button.arm();
        } else if (split && button.isArmed()) {
            button.disarm();
            button.fire();
        } else if (!split && pressed && button.isShowing()) {
            button.hide();
        } else if (!split && pressed) {
            button.show();
        }
        event.consume();
    }

    // The label of a SplitMenuButton works like a button with the stock ButtonBehavior. It is armed while the finger is
    // on it and fires at the lift.
    private void onLabelPressed(MouseEvent event) {
        var button = getSkinnable();
        if (button.isShowing()) {
            button.hide();
        }
        if (button.isFocusTraversable()) {
            button.requestFocus();
        }
        if (event.getButton() == MouseButton.PRIMARY) {
            button.arm();
        }
    }

    private void onLabelReleased(MouseEvent event) {
        var button = getSkinnable();
        if (button.isArmed()) {
            button.fire();
            button.disarm();
        }
    }

    private void onLabelEntered(MouseEvent event) {
        if (getSkinnable().isPressed()) {
            getSkinnable().arm();
        }
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + label.minWidth(height) + snapSizeX(arrowButton.minWidth(height)) + rightInset;
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + Math.max(label.minHeight(width), snapSizeY(arrowButton.minHeight(-1))) + bottomInset;
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + label.prefWidth(height) + snapSizeX(arrowButton.prefWidth(height)) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + Math.max(label.prefHeight(width), snapSizeY(arrowButton.prefHeight(-1))) + bottomInset;
    }

    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return getSkinnable().prefWidth(height);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return getSkinnable().prefHeight(width);
    }

    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        double arrowButtonWidth = snapSizeX(arrowButton.prefWidth(-1));
        label.resizeRelocate(x, y, w - arrowButtonWidth, h);
        arrowButton.resizeRelocate(x + (w - arrowButtonWidth), y, arrowButtonWidth, h);
    }

    @Override
    protected Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.MNEMONIC) {
            return label.queryAccessibleAttribute(AccessibleAttribute.MNEMONIC);
        }
        // A MenuButton has no text attribute of its own. The label's is the text without the mnemonic's underscore.
        if (attribute == AccessibleAttribute.TEXT) {
            String own = getSkinnable().getAccessibleText();
            return own != null && !own.isEmpty() ? own : label.queryAccessibleAttribute(AccessibleAttribute.TEXT);
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    /**
     * The button's text and graphic in a Label of its own with the style class label, padded and colored by the
     * themes, as the stock skins' LabeledImpl. It has the text properties set on the button by CSS or the app.
     */
    private static final class ButtonLabel extends Label implements InvalidationListener {

        ButtonLabel(Labeled button) {
            this.button = button;
            setText(button.getText());
            setGraphic(button.getGraphic());
            setLabelFor(button);
            mnemonicParsingProperty().bind(button.mnemonicParsingProperty());
            button.textProperty().addListener(this);
            button.graphicProperty().addListener(this);
            for (CssMetaData<? extends Styleable, ?> metaData : MIRRORED) {
                if (getStyleableProperty(metaData, button) instanceof Observable observable) {
                    observable.addListener(this);
                    if (getStyleableProperty(metaData, button).getStyleOrigin() != null) {
                        invalidated(observable);
                    }
                }
            }
        }

        void dispose() {
            mnemonicParsingProperty().unbind();
            button.textProperty().removeListener(this);
            button.graphicProperty().removeListener(this);
            for (CssMetaData<? extends Styleable, ?> metaData : MIRRORED) {
                if (getStyleableProperty(metaData, button) instanceof Observable observable) {
                    observable.removeListener(this);
                }
            }
        }

        @Override
        public void invalidated(Observable observable) {
            if (observable == button.textProperty()) {
                setText(button.getText());
            } else if (observable == button.graphicProperty()) {
                // one from -fx-graphic comes with its url below
                var origin = ((StyleableProperty<?>) button.graphicProperty()).getStyleOrigin();
                if (origin == null || origin == StyleOrigin.USER) {
                    setGraphic(button.getGraphic());
                }
            } else if (observable instanceof StyleableProperty<?> from && from.getCssMetaData() != null) {
                getStyleableProperty(from.getCssMetaData(), this).applyStyle(from.getStyleOrigin(), from.getValue());
            }
        }

        @SuppressWarnings("unchecked")
        private static StyleableProperty<Object> getStyleableProperty(CssMetaData<? extends Styleable, ?> metaData, Labeled labeled) {
            return ((CssMetaData<Styleable, Object>) metaData).getStyleableProperty(labeled);
        }

        private final Labeled button;

        // Labeled's own, not a Region's, which would apply the button's padding and opacity a second time
        private static final List<CssMetaData<? extends Styleable, ?>> MIRRORED;

        static {
            var list = new ArrayList<>(Labeled.getClassCssMetaData());
            list.removeAll(Region.getClassCssMetaData());
            list.removeIf(metaData -> "-fx-skin".equals(metaData.getProperty()));
            MIRRORED = Collections.unmodifiableList(list);
        }

    }

    private final boolean split;
    private final ButtonLabel label;
    private final StackPane arrow = new StackPane();
    private final StackPane arrowButton = new StackPane();
    // the stock menu's window, which shows without a root above the button
    private final ContextMenu popup = new ContextMenu();
    private final MenuTouch touch;
    private final EventHandler<WindowEvent> onPopupShown = event -> onPopupShown();
    private final EventHandler<KeyEvent> onKeyed = this::onKeyEvent;
    private final EventHandler<MouseEvent> onLabelPressed = this::onLabelPressed;
    private final EventHandler<MouseEvent> onLabelReleased = this::onLabelReleased;
    private final EventHandler<MouseEvent> onLabelEntered = this::onLabelEntered;
    private final EventHandler<MouseEvent> onLabelExited = event -> getSkinnable().disarm();
    private final EventHandler<ActionEvent> onAction = event -> getSkinnable().show();
    // the menu in the scene, once it showed there
    private SceneMenu sceneMenu;

}
