package us.hebi.mobilefx.controls;

/**
 * What happens to the software keyboard when a drag scrolls a ScrollPane or a ListView, see
 * {@link InputTraits#setKeyboardDismissMode}. Similar to keyboardDismissMode of UIScrollView in UIKit.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public enum KeyboardDismissMode {
    /**
     * The keyboard stays open. This is the default on Android, as in Compose. It is also the default in UIKit, but not
     * on iOS here.
     */
    NONE,
    /**
     * The keyboard closes as soon as the drag starts. This is the default on iOS, as in SwiftUI.
     */
    ON_DRAG,
    /**
     * The keyboard follows a finger that drags into it, and closes or opens again on release, as in the message list of
     * a messenger. On Android a drag down closes the keyboard before the content scrolls, and a drag up at the end of
     * the content opens it, like imeNestedScroll in Compose. Hosts that can't move the keyboard (before Android 11)
     * close it as with ON_DRAG.
     */
    INTERACTIVE
}
