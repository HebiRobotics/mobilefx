package us.hebi.mobilefx.controls;

/**
 * KeyboardDismissMode as UIScrollView's keyboardDismissMode: what a drag that scrolls a ScrollPane or a ListView does
 * to the software keyboard
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public enum KeyboardDismissMode {
    /**
     * The keyboard stays, as UIKit's default and Compose's scrolling
     */
    NONE,
    /**
     * The keyboard goes down as soon as the drag starts, the iOS default here, as SwiftUI's
     */
    ON_DRAG,
    /**
     * The keyboard follows a finger that drags into it and goes down or back up on release, as a messenger's list.
     * On Android a drag down closes it before the content scrolls and a drag up at the end opens it, as Compose's
     * imeNestedScroll. Puts it down as ON_DRAG where the host cannot move it, before Android 11
     */
    INTERACTIVE
}
