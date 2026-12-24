package us.hebi.mobilefx.controls;

/**
 * An overlay on the {@link MobileRoot} that is closed by the back action and by a navigation to another page
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
interface BackClosable {

    /**
     * Whether the overlay is open. The value turns false as soon as the overlay starts to close, even if the animation
     * is still running.
     */
    boolean isShowing();

    void hide();

}
