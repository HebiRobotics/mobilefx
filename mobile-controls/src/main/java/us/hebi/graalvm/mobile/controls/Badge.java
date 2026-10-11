package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.Label;

/**
 * Short status label in a tinted box, e.g. a temperature warning in a device row
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class Badge extends Label {

    public enum Kind {OK, WARNING, ERROR, BOOT, MUTED}

    public Badge(Kind kind, String text) {
        super(text);
        getStyleClass().addAll("badge", kind.name().toLowerCase());
    }

}
