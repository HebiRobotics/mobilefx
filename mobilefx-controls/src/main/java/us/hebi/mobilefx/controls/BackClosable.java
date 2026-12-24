package us.hebi.mobilefx.controls;

/**
 * Something on a layer of the {@link MobileRoot} that back closes and a navigation takes along
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
interface BackClosable {

    /**
     * False once it closes, also while it is leaving
     */
    boolean isShowing();

    void hide();

}
