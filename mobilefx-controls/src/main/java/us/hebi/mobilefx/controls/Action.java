package us.hebi.mobilefx.controls;

import java.util.List;
import java.util.Objects;

/**
 * An action with a text and an optional icon, for an {@link ActionSheet} or behind a {@link SwipeRow}. Similar to
 * UIAlertAction and UIContextualAction in UIKit.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public final class Action {

    public Action(String text, Runnable onAction, ActionStyle... styles) {
        this(null, text, null, onAction, styles);
    }

    public Action(Icon icon, String text, Runnable onAction, ActionStyle... styles) {
        this(icon, text, null, onAction, styles);
    }

    /**
     * @param icon null for none
     * @param hint a line with more information, such as why the action is disabled, null for none
     */
    public Action(Icon icon, String text, String hint, Runnable onAction, ActionStyle... styles) {
        this.icon = icon;
        this.text = Objects.requireNonNull(text, "text");
        this.hint = hint;
        this.onAction = Objects.requireNonNull(onAction, "onAction");
        this.styles = List.of(styles);
    }

    public Icon getIcon() {
        return icon;
    }

    public String getText() {
        return text;
    }

    public String getHint() {
        return hint;
    }

    public Runnable getOnAction() {
        return onAction;
    }

    public List<ActionStyle> getStyles() {
        return styles;
    }

    private final Icon icon;
    private final String text;
    private final String hint;
    private final Runnable onAction;
    private final List<ActionStyle> styles;

}
