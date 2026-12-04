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
     * The keyboard stays, as with UIKit's default. Compose's scrolling does the same.
     */
    NONE,
    /**
     * The keyboard goes down as soon as the drag starts. The iOS default here, as in SwiftUI
     */
    ON_DRAG,
    /**
     * The keyboard follows a finger that drags into it, and goes down or back up on release, as in a messenger's
     * list. On Android a drag down closes the keyboard before the content scrolls, and a drag up at the end opens the
     * keyboard, as Compose's imeNestedScroll does. Where the host cannot move the keyboard, before Android 11, it hides
     * as with ON_DRAG
     */
    INTERACTIVE
}
