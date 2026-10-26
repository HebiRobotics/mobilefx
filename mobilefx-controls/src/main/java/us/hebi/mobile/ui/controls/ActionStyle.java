package us.hebi.mobile.ui.controls;

/**
 * How an action of an {@link ActionSheet}, a {@link BottomSheet}, a {@link SwipeRow} or a {@link SceneDialog} looks and acts
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public enum ActionStyle {
    /**
     * Destructive, e.g. Delete, which the themes draw red
     */
    DESTRUCTIVE,
    /**
     * Grayed out and ignores taps as UIAlertAction.isEnabled, a sheet's hint says why. A swipe action is never disabled
     */
    DISABLED
}
