package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableProperty;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * TitledPane as an expandable section, after SwiftUI's DisclosureGroup on iOS and Compose's expandable list items
 * on Android: the title ("title") with its text ("text") and at its end a chevron ("arrow-button") that turns from
 * -mobile-chevron-rotate to -mobile-chevron-rotate-expanded, UIKit's right to down and Material's expand_more to
 * expand_less, and under it the content ("content"), which a tap on the title or Space shows and hides. The height
 * springs open and shut while the chevron turns, both jump without motion or for a TitledPane that is not animated.
 * One that is not collapsible has no chevron and takes no tap. In an Accordion one section is open at a time
 * ({@link DisclosureAccordionSkin}). Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = TitledPane.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class DisclosureTitledPaneSkin extends MotionSkin<TitledPane> {

    public DisclosureTitledPaneSkin(TitledPane control) {
        super(control);
        text.getStyleClass().addAll("text", TextRole.BODY.getStyleClass());
        text.textProperty().bind(control.textProperty());
        text.graphicProperty().bind(control.graphicProperty());
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);
        arrow.getStyleClass().add("arrow-button");
        Nodes.bindShown(arrow, control.collapsibleProperty());
        title.getStyleClass().add("title");
        title.setAlignment(Pos.CENTER_LEFT);
        Gestures.target(title).onTap(this::toggle);
        content.getStyleClass().add("content");
        content.setClip(clip);
        updateContent();
        getChildren().setAll(content, title);
        expansion.set(control.isExpanded() ? 1 : 0);

        registerChangeListener(control.contentProperty(), obs -> updateContent());
        registerChangeListener(control.expandedProperty(), obs -> {
            double target = control.isExpanded() ? 1 : 0;
            if (control.isAnimated()) {
                expansion.animateTo(target);
            } else {
                expansion.set(target);
            }
        });
        control.addEventHandler(KeyEvent.KEY_PRESSED, onKey);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventHandler(KeyEvent.KEY_PRESSED, onKey);
        text.textProperty().unbind();
        text.graphicProperty().unbind();
        content.getChildren().clear();
        super.dispose();
    }

    /**
     * How far it is open, 0 for closed and 1 for open, for the tests
     */
    double getExpansion() {
        return expansion.get();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + Math.max(title.prefWidth(-1), content.prefWidth(-1)) + rightInset;
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double inner = width < 0 ? -1 : width - leftInset - rightInset;
        // the title wraps at its last width for a parent that asks without one, as for a content without a bias
        double titleWidth = width < 0 && getSkinnable().getWidth() > 0 ? getSkinnable().getWidth() - leftInset - rightInset : inner;
        askedTitleHeight = titleHeight(titleWidth);
        return topInset + askedTitleHeight + snapSizeY(content.prefHeight(inner)) * expansion.get() + bottomInset;
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    // The content at its full height under the title, cut off at the section's bottom
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double titleHeight = titleHeight(width);
        if (titleHeight != askedTitleHeight) {
            // a title that wraps differently at the width it got than at the one it was asked at
            askedTitleHeight = titleHeight;
            getSkinnable().requestLayout();
        }
        title.resizeRelocate(x, y, width, titleHeight);
        content.resizeRelocate(x, y + titleHeight, width, snapSizeY(content.prefHeight(width)));
        double shown = Math.max(0, height - titleHeight);
        clip.setWidth(width);
        clip.setHeight(shown);
        content.setVisible(shown > 0);
    }

    private double titleHeight(double width) {
        return snapSizeY(Skins.height(title, width));
    }

    private void toggle() {
        var control = getSkinnable();
        if (control.isCollapsible()) {
            control.setExpanded(!control.isExpanded());
        }
    }

    private void updateContent() {
        var node = getSkinnable().getContent();
        content.getChildren().setAll(node == null ? List.of() : List.of(node));
    }

    private void show(double fraction) {
        chevron.setRotate(rotate.get() + (rotateExpanded.get() - rotate.get()) * fraction);
        getSkinnable().requestLayout();
    }

    private void handle(KeyEvent event) {
        switch (event.getCode()) {
            case SPACE, ENTER -> {
                toggle();
                event.consume();
            }
            default -> {
            }
        }
    }

    private final Label text = new Label();
    private final Node chevron = Icons.CHEVRON.create();
    private final StackPane arrow = new StackPane(chevron);
    private final HBox title = new HBox(text, arrow);
    private final StackPane content = new StackPane();
    private final Rectangle clip = new Rectangle();
    private final EventHandler<KeyEvent> onKey = this::handle;
    private double askedTitleHeight;
    private final StyleableDoubleProperty rotate = new SimpleStyleableDoubleProperty(CHEVRON_ROTATE, this, "chevronRotate", DEFAULT_ROTATE) {
        @Override
        protected void invalidated() {
            show(expansion.get());
        }
    };
    private final StyleableDoubleProperty rotateExpanded = new SimpleStyleableDoubleProperty(CHEVRON_ROTATE_EXPANDED, this, "chevronRotateExpanded", DEFAULT_ROTATE_EXPANDED) {
        @Override
        protected void invalidated() {
            show(expansion.get());
        }
    };
    private final Value expansion = value(Motion.DISCLOSURE, Motion.LONG, Motion.STANDARD, PRECISION, this::show);

    // of the fraction open, about 0.3 px of a 300 px content
    private static final double PRECISION = 0.001;
    // UIKit's chevron right, then down, and Material's expand_more, then expand_less, of the right chevron
    private static final double DEFAULT_ROTATE = Motion.ANDROID ? 90 : 0;
    private static final double DEFAULT_ROTATE_EXPANDED = Motion.ANDROID ? 270 : 90;

    private static final CssMetaData<TitledPane, Number> CHEVRON_ROTATE = new CssMetaData<>("-mobile-chevron-rotate",
            StyleConverter.getSizeConverter(), DEFAULT_ROTATE) {
        @Override
        public boolean isSettable(TitledPane control) {
            return control.getSkin() instanceof DisclosureTitledPaneSkin skin && !skin.rotate.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(TitledPane control) {
            return control.getSkin() instanceof DisclosureTitledPaneSkin skin ? skin.rotate : Skins.detached(this);
        }
    };
    private static final CssMetaData<TitledPane, Number> CHEVRON_ROTATE_EXPANDED = new CssMetaData<>("-mobile-chevron-rotate-expanded",
            StyleConverter.getSizeConverter(), DEFAULT_ROTATE_EXPANDED) {
        @Override
        public boolean isSettable(TitledPane control) {
            return control.getSkin() instanceof DisclosureTitledPaneSkin skin && !skin.rotateExpanded.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(TitledPane control) {
            return control.getSkin() instanceof DisclosureTitledPaneSkin skin ? skin.rotateExpanded : Skins.detached(this);
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(MotionSkin.getClassCssMetaData());
        list.add(CHEVRON_ROTATE);
        list.add(CHEVRON_ROTATE_EXPANDED);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
