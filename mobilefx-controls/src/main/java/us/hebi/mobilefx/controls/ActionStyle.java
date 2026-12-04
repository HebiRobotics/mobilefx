package us.hebi.mobilefx.controls;

/**
 * How an action of an {@link ActionSheet}, a {@link BottomSheet}, a {@link SwipeRow}, or a {@link SceneDialog} looks
 * and acts
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public enum ActionStyle {
    /**
     * Destructive, such as Delete, drawn red by the themes
     */
    DESTRUCTIVE,
    /**
     * Grayed out and ignores taps, as UIAlertAction.isEnabled. A sheet's hint says why. A swipe action is never
     * disabled
     */
    DISABLED
}
