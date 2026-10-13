package us.hebi.graalvm.mobile.controls;

/**
 * Something on a layer of the {@link MobileRoot} that back closes and that a navigation takes along
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
interface Overlay {

    /**
     * False once it closes, also while it leaves
     */
    boolean isShowing();

    void close();

}
