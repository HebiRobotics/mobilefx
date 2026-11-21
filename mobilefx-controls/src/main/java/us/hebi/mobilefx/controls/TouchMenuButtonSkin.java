package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.css.CssMetaData;
import javafx.css.StyleOrigin;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.scene.AccessibleAttribute;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.control.SkinBase;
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
 * phones' touch ({@link MenuTouch}): the menu opens at the press and takes that finger for -mobile-motion ios,
 * and opens when the finger lifts on the button for android. A SplitMenuButton's arrow takes that touch and its
 * label stays a button. With a {@link MobileRoot} above the button the menu shows in the scene
 * ({@link SceneMenu}), without one in the stock ContextMenu's window. The stock skins show that window from a
 * listener they keep private. Item accelerators and mnemonics are a desktop's and left out.
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Reachable(condition = MenuButton.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class TouchMenuButtonSkin extends SkinBase<MenuButton> {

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
        registerChangeListener(control.showingProperty(), observable -> showing());
        // e.g. a hardware keyboard's Tab away from the open menu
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

        touch = new MenuTouch(control, split ? arrowButton : control, motion);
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

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public void dispose() {
        var control = getSkinnable();
        if (control == null) {
            return;
        }
        touch.dispose();
        if (sceneMenu != null) {
            sceneMenu.dismiss();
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

    // In the scene on the root above the button, else in the stock menu's window as the stock skins show it
    private void showing() {
        var button = getSkinnable();
        var root = button.isShowing() ? MobileRoot.of(button) : null;
        boolean inScene = root != null && !button.getItems().isEmpty();
        if (inScene) {
            if (sceneMenu == null) {
                sceneMenu = new SceneMenu(button, false, button::hide);
            }
            // UIMenu lies over its button, a SplitMenuButton's label is a button beside the arrow
            sceneMenu.show(root, button.getItems(), -1, !split && motion.get() == Motion.Scheme.IOS);
        } else if (sceneMenu != null) {
            sceneMenu.dismiss();
        }
        if (!button.isShowing() || root != null) {
            popup.hide();
        } else if (!popup.isShowing()) {
            popup.show(button, button.getPopupSide(), 0, 0);
        }
        touch.shown(inScene ? sceneMenu : null);
        // the button fades back from its open look once the menu goes, as after a lift
        if (!button.isShowing() && MobileTheme.getPlatform() == MobileOs.IOS) {
            button.pseudoClassStateChanged(LiftBand.RELEASED, true);
            MobileRoot.afterNextLayout(button, () -> button.pseudoClassStateChanged(LiftBand.RELEASED, false));
        }
    }

    // the keys of a keyboard go to the window's rows, as the stock MenuButtonSkin
    private void popupShown() {
        if (!split && popup.getSkin() != null && popup.getSkin().getNode() != null) {
            popup.getSkin().getNode().requestFocus();
        }
    }

    // A hardware keyboard's Space and Enter open and close the menu at the press. A SplitMenuButton's arm it and
    // fire its action at the release, as the stock behaviors.
    private void keyed(KeyEvent event) {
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

    // A SplitMenuButton's label is a button as the stock ButtonBehavior's: armed while the finger is on it, and it
    // fires at the lift
    private void labelPressed(MouseEvent event) {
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

    private void labelReleased(MouseEvent event) {
        var button = getSkinnable();
        if (button.isArmed()) {
            button.fire();
            button.disarm();
        }
    }

    private void labelEntered(MouseEvent event) {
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
        // a MenuButton has no text attribute of its own, the label's is the text without the mnemonic's underscore
        if (attribute == AccessibleAttribute.TEXT) {
            String own = getSkinnable().getAccessibleText();
            return own != null && !own.isEmpty() ? own : label.queryAccessibleAttribute(AccessibleAttribute.TEXT);
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    /**
     * The button's text and graphic in a Label of its own with the style class label, which the themes pad and
     * color, as the stock skins' LabeledImpl: it has the text properties that CSS or the app set on the button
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
                if (property(metaData, button) instanceof Observable observable) {
                    observable.addListener(this);
                    if (property(metaData, button).getStyleOrigin() != null) {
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
                if (property(metaData, button) instanceof Observable observable) {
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
                property(from.getCssMetaData(), this).applyStyle(from.getStyleOrigin(), from.getValue());
            }
        }

        @SuppressWarnings("unchecked")
        private static StyleableProperty<Object> property(CssMetaData<? extends Styleable, ?> metaData, Labeled labeled) {
            return ((CssMetaData<Styleable, Object>) metaData).getStyleableProperty(labeled);
        }

        private final Labeled button;

        // Labeled's own, not a Region's, which would apply e.g. the button's padding and opacity a second time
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
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    private final EventHandler<WindowEvent> onPopupShown = event -> popupShown();
    private final EventHandler<KeyEvent> onKeyed = this::keyed;
    private final EventHandler<MouseEvent> onLabelPressed = this::labelPressed;
    private final EventHandler<MouseEvent> onLabelReleased = this::labelReleased;
    private final EventHandler<MouseEvent> onLabelEntered = this::labelEntered;
    private final EventHandler<MouseEvent> onLabelExited = event -> getSkinnable().disarm();
    private final EventHandler<ActionEvent> onAction = event -> getSkinnable().show();
    // the menu in the scene, once it showed there
    private SceneMenu sceneMenu;

    // the property is the skin's, which only the current skin of a control has
    private static final CssMetaData<MenuButton, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof TouchMenuButtonSkin skin ? skin.motion : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(SkinBase.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
