package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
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

import java.util.List;

/**
 * Shows a TitledPane as an expandable section. The title ("title") has a text ("text") and a chevron ("arrow-button")
 * at the end. The content ("content") is below the title. A tap on the title, Space, or Enter shows and hides the
 * content.
 * <p>
 * The height is animated while the chevron turns from -mobile-chevron-rotate to -mobile-chevron-rotate-expanded:
 * <ul>
 * <li>iOS: from right to down, like in UIKit</li>
 * <li>Android: from expand_more to expand_less in Material</li>
 * </ul>
 * Both change immediately if animations are off or if the TitledPane is not animated. A TitledPane that is not
 * collapsible has no chevron and ignores taps. In an Accordion only one section is open at a time
 * ({@link DisclosureAccordionSkin}).
 * <p>
 * Similar to DisclosureGroup in SwiftUI and to the expandable list items in Compose. Public for the stylesheet, not
 * API.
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
        Gestures.install(title).onTap(this::toggle);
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
     * How far the section is open, from 0 (closed) to 1 (open). Only used by tests.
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
        // a parent may ask without a width, as for content without a bias. The title then wraps at its last width.
        double titleWidth = width < 0 && getSkinnable().getWidth() > 0 ? getSkinnable().getWidth() - leftInset - rightInset : inner;
        askedTitleHeight = computeTitleHeight(titleWidth);
        return topInset + askedTitleHeight + snapSizeY(content.prefHeight(inner)) * expansion.get() + bottomInset;
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    // the content has its full height below the title and gets cut off at the bottom of the section
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double titleHeight = computeTitleHeight(width);
        if (titleHeight != askedTitleHeight) {
            // the title wraps differently at the actual width than at the width that was asked for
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

    private double computeTitleHeight(double width) {
        return snapSizeY(Skins.computeHeight(title, width));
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
    private final AnimatedValue expansion = createAnimatedValue(Motion.DISCLOSURE, Motion.LONG, Motion.STANDARD, PRECISION, this::show);

    // fraction of the expansion, about 0.3 px for a content height of 300 px
    private static final double PRECISION = 0.001;
    // rotates a chevron that points right: to right and down for UIKit, to expand_more and expand_less for Material
    private static final double DEFAULT_ROTATE = Motion.ANDROID ? 90 : 0;
    private static final double DEFAULT_ROTATE_EXPANDED = Motion.ANDROID ? 270 : 90;

    private static final CssMetaData<TitledPane, Number> CHEVRON_ROTATE = Css.createSize("-mobile-chevron-rotate", DEFAULT_ROTATE,
            control -> control.getSkin() instanceof DisclosureTitledPaneSkin skin ? skin.rotate : null);
    private static final CssMetaData<TitledPane, Number> CHEVRON_ROTATE_EXPANDED = Css.createSize("-mobile-chevron-rotate-expanded", DEFAULT_ROTATE_EXPANDED,
            control -> control.getSkin() instanceof DisclosureTitledPaneSkin skin ? skin.rotateExpanded : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(MotionSkin.getClassCssMetaData(),
            CHEVRON_ROTATE, CHEVRON_ROTATE_EXPANDED);

}
