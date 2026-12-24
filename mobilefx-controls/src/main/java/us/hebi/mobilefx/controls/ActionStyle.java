package us.hebi.mobilefx.controls;

/**
 * The look and behavior of an action in an {@link ActionSheet}, a {@link BottomSheet}, a {@link SwipeRow}, or a
 * {@link SceneDialog}
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public enum ActionStyle {
    /**
     * A destructive action, such as Delete. The themes show it in red.
     */
    DESTRUCTIVE,
    /**
     * The action is grayed out and ignores taps. In a sheet, a hint can explain why. Swipe actions can't be disabled.
     * Similar to UIAlertAction.isEnabled in UIKit.
     */
    DISABLED
}
