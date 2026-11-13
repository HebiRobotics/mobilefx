package us.hebi.mobilefx.controls;

import javafx.scene.Node;

/**
 * The style classes an app sets on controls that both themes style, as AtlantaFX's Styles but with the themes'
 * own names, e.g. {@code destructive} for UIKit's destructive actions.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public final class Styles {

    /** A button in the accent color */
    public static final String ACCENT = "accent";

    /** A button in the success color */
    public static final String SUCCESS = "success";

    /** A button in the error color */
    public static final String DANGER = "danger";

    /** A destructive action in the error color: a menu item, swipe action or dialog button */
    public static final String DESTRUCTIVE = "destructive";

    /** A button, toggle or menu button without a background, in the accent color */
    public static final String FLAT = "flat";

    /** A button or icon button in a container color, M3's tonal button */
    public static final String TONAL = "tonal";

    /** A button, card or chip with a shadow */
    public static final String ELEVATED = "elevated";

    /** An icon button with a filled background, and on Android a filled text field */
    public static final String FILLED = "filled";

    /** An icon button or card with an outline */
    public static final String OUTLINED = "outlined";

    /** A button or menu button that shows only its graphic */
    public static final String BUTTON_ICON = "button-icon";

    /** A smaller button, toggle button or joystick */
    public static final String SMALL = "small";

    /** A larger button, toggle button or joystick */
    public static final String LARGE = "large";

    /** A label in the secondary text color */
    public static final String TEXT_MUTED = "text-muted";

    /** A container whose content and overlays take the dark scheme */
    public static final String DARK_SCHEME = "dark-scheme";

    /** A container whose content and overlays take the light scheme */
    public static final String LIGHT_SCHEME = "light-scheme";

    /** Adds the style class to the node, or removes it if the node has it */
    public static void toggleStyleClass(Node node, String styleClass) {
        if (!node.getStyleClass().removeAll(styleClass)) {
            node.getStyleClass().add(styleClass);
        }
    }

    private Styles() {
    }

}
