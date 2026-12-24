package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.geometry.HPos;
import javafx.geometry.VPos;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.List;

/**
 * FloatingActionButton as Material 3's FAB. iOS has no FAB, so there it is the last button of the top bar. It holds
 * the main action of a page, such as a new recording. A Button with the style class "fab" and the ripple of
 * Android's buttons. It is medium or large by {@link #sizeProperty()}, extended with a label, or small, which
 * Material 3 Expressive deprecates. The extended one collapses to the icon by {@link #expandedProperty()}, and on
 * Android also as the page scrolls by {@link #collapsesOnScrollProperty()}. On iOS a {@link Shell} shows the action
 * in the top bar as the icon alone, and in a bottom app bar with the text as its title after the icon. A screen
 * reader reads the label, or the icon's text unless the app sets the accessible text. On a {@link Page} the shell
 * controls its visibility.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class FloatingActionButton extends Button {

    /**
     * Material 3's sizes. Each but REGULAR is also a style class
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Size {SMALL, REGULAR, MEDIUM, LARGE}

    /**
     * Extended while it has a text, the label after the icon
     */
    public FloatingActionButton() {
        getStyleClass().add("fab");
        icon.addListener((obs, old, value) -> setGraphic(value == null ? null : value.create()));
        size.addListener((obs, old, value) -> {
            if (old != null) {
                getStyleClass().remove(old.name().toLowerCase());
            }
            if (value != null && value != Size.REGULAR) {
                getStyleClass().add(value.name().toLowerCase());
            }
        });
        textProperty().addListener(obs -> updateExtended());
        collapsesOnScroll.addListener(obs -> updateExpandedFromScroll());
        width.setValue(1);
        label.setValue(1);
        setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        setCache(true);
    }

    public FloatingActionButton(Icon icon, Runnable action) {
        this(icon, null, action);
    }

    /**
     * The extended FAB, the label after the icon
     */
    public FloatingActionButton(Icon icon, String text, Runnable action) {
        this();
        setIcon(icon);
        setText(text == null ? "" : text);
        setOnAction(event -> action.run());
    }

    /**
     * REGULAR by default. SMALL is deprecated by Material 3 Expressive
     */
    public final ObjectProperty<Size> sizeProperty() {
        return size;
    }

    public final Size getSize() {
        return size.get();
    }

    public final void setSize(Size value) {
        size.set(value);
    }

    /**
     * True by default. False shows the icon alone at the regular size, as Compose's ExtendedFloatingActionButton with
     * expanded false. On iOS the bottom app bar's item keeps its title.
     */
    public final BooleanProperty expandedProperty() {
        return expanded;
    }

    public final boolean isExpanded() {
        return expanded.get();
    }

    public final void setExpanded(boolean value) {
        expanded.set(value);
    }

    /**
     * False by default. On Android true collapses the button once the page's ScrollPane leaves its top. The button
     * expands again once the ScrollPane is back at its top, as Compose's sample does with the list's first visible
     * item. While false {@link #expandedProperty()} is up to the app. Does nothing on iOS.
     */
    public final BooleanProperty collapsesOnScrollProperty() {
        return collapsesOnScroll;
    }

    public final boolean isCollapsesOnScroll() {
        return collapsesOnScroll.get();
    }

    public final void setCollapsesOnScroll(boolean value) {
        collapsesOnScroll.set(value);
    }

    public final ObjectProperty<Icon> iconProperty() {
        return icon;
    }

    public final Icon getIcon() {
        return icon.get();
    }

    public final void setIcon(Icon value) {
        icon.set(value);
    }

    // from the regular size to the label's width and back
    @Override
    protected double computePrefWidth(double height) {
        double extended = super.computePrefWidth(height);
        double progress = width.getValue();
        if (progress >= 1) {
            return extended;
        }
        double regular = prefHeight(-1);
        return regular + (extended - regular) * progress;
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.TEXT && getAccessibleText() == null && isEmpty(getText()) && getIcon() != null) {
            return getIcon().getText();
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    // the page's scroller, set by the shell as it builds the page's view
    void setCollapseScroll(ScrollPane scroll) {
        if (collapseScroll != null) {
            return;
        }
        collapseScroll = scroll;
        scroll.vvalueProperty().addListener(obs -> updateExpandedFromScroll());
        updateExpandedFromScroll();
    }

    void setMaterial(boolean material) {
        this.material = material;
        updateExpandedFromScroll();
    }

    private void updateExpandedFromScroll() {
        if (material && isCollapsesOnScroll() && collapseScroll != null) {
            setExpanded(Scrolling.getVerticalOffset(collapseScroll) <= 0);
        }
    }

    // The same action as an icon button for the top bar or the toolbar on iOS. If the FAB has a text, the toolbar shows
    // it as the title after the icon, like a Label with titleAndIcon in a SwiftUI toolbar. The top bar does not.
    IconButton getToolbarButton() {
        if (toolbarButton == null) {
            var title = new Label();
            title.getStyleClass().addAll("title", TextRole.BODY.getStyleClass());
            title.textProperty().bind(textProperty());
            Nodes.bindShown(title, textProperty().isNotEmpty());
            title.setMinWidth(Region.USE_PREF_SIZE);
            toolbarButton = new IconButton(null, this::fire) {
                @Override
                protected double computePrefWidth(double height) {
                    if (!isTitleShown(title)) {
                        return super.computePrefWidth(height);
                    }
                    var icon = findIcon();
                    double iconWidth = icon == null ? 0 : icon.prefWidth(-1) + title.getGraphicTextGap();
                    return snappedLeftInset() + iconWidth + title.prefWidth(-1) + snappedRightInset();
                }

                @Override
                protected void layoutChildren() {
                    if (!isTitleShown(title)) {
                        super.layoutChildren();
                        return;
                    }
                    double x = snappedLeftInset();
                    double y = snappedTopInset();
                    double height = getHeight() - y - snappedBottomInset();
                    var icon = findIcon();
                    if (icon != null) {
                        double iconWidth = icon.prefWidth(-1);
                        layoutInArea(icon, x, y, iconWidth, height, 0, HPos.LEFT, VPos.CENTER);
                        x += iconWidth + title.getGraphicTextGap();
                    }
                    layoutInArea(title, x, y, title.prefWidth(-1), height, 0, HPos.LEFT, VPos.CENTER);
                }

                private Node findIcon() {
                    var first = getChildren().getFirst();
                    return first == title ? null : first;
                }
            };
            toolbarButton.getChildren().add(title);
            toolbarButton.getStyleClass().add("fab-action");
            InvalidationListener titled = obs -> toolbarButton.pseudoClassStateChanged(TITLED, isTitleShown(title));
            title.visibleProperty().addListener(titled);
            title.contentDisplayProperty().addListener(titled);
            titled.invalidated(null);
            toolbarButton.iconProperty().bind(iconProperty());
            toolbarButton.disableProperty().bind(disableProperty());
            toolbarButton.accessibleTextProperty().bind(Bindings.createStringBinding(() -> {
                String text = getAccessibleText() != null ? getAccessibleText() : getText();
                return isEmpty(text) && getIcon() != null ? getIcon().getText() : text;
            }, accessibleTextProperty(), textProperty(), iconProperty()));
        }
        return toolbarButton;
    }

    // whether the bar item shows the text after the icon. The theme hides it in the top bar on iOS.
    private static boolean isTitleShown(Label title) {
        return title.isManaged() && title.getContentDisplay() != ContentDisplay.GRAPHIC_ONLY;
    }

    // the same action for the navigation rail on Android, extended with the label in the expanded rail
    FloatingActionButton getRailButton() {
        if (railButton == null) {
            railButton = new FloatingActionButton(null, this::fire);
            railButton.iconProperty().bind(iconProperty());
            railButton.textProperty().bind(textProperty());
            railButton.disableProperty().bind(disableProperty());
            railButton.accessibleTextProperty().bind(getToolbarButton().accessibleTextProperty());
        }
        return railButton;
    }

    // Compose's extendedFabExpandAnimation and extendedFabCollapseAnimation (FloatingActionButton.kt, androidx-main):
    // fadeIn(DefaultEffects) + expandHorizontally(FastSpatial), fadeOut(FastEffects) +
    // shrinkHorizontally(DefaultSpatial) as springs of the scheme, and the Views scheme with standard's (Views' own
    // motion not measured)
    private void animateExpanded() {
        if (!Motion.isAnimated(this) || isEmpty(getText())) {
            jumpToExpanded();
            return;
        }
        double target = isExpanded() ? 1 : 0;
        var motion = scheme.get() == MobileTheme.AndroidMotion.VIEWS ? MobileTheme.AndroidMotion.STANDARD : scheme.get();
        width.animateTo(target, (isExpanded() ? Motion.Token.FAST_SPATIAL : Motion.Token.DEFAULT_SPATIAL).getSpring(motion, this));
        label.animateTo(target, (isExpanded() ? Motion.Token.DEFAULT_EFFECTS : Motion.Token.FAST_EFFECTS).getSpring(motion, this));
        updateExtended();
    }

    private void jumpToExpanded() {
        double target = isExpanded() ? 1 : 0;
        width.setValue(target);
        label.setValue(target);
        updateExtended();
    }

    // without an animation, such as for the button of the rail when the rail appears or the window gets resized
    void setExpandedImmediately(boolean value) {
        setExpanded(value);
        jumpToExpanded();
    }

    // extended while it has a text and is expanded or expanding, :collapsed while narrower than its label
    private void updateExtended() {
        boolean extended = !isEmpty(getText()) && (isExpanded() || width.getValue() > 0);
        if (!extended) {
            getStyleClass().remove("extended");
        } else if (!getStyleClass().contains("extended")) {
            getStyleClass().add("extended");
        }
        pseudoClassStateChanged(COLLAPSED, !isExpanded() || width.getValue() < 1);
    }

    private void fadeLabel(double opacity) {
        if (lookup(".text") instanceof Node text) {
            text.setOpacity(opacity);
        }
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getControlCssMetaData() {
        return CSS_META_DATA;
    }

    private static boolean isEmpty(String text) {
        return text == null || text.isEmpty();
    }

    private final ObjectProperty<Icon> icon = new SimpleObjectProperty<>(this, "icon");
    private final ObjectProperty<Size> size = new SimpleObjectProperty<>(this, "size", Size.REGULAR);
    private final BooleanProperty expanded = new SimpleBooleanProperty(this, "expanded", true) {
        @Override
        protected void invalidated() {
            animateExpanded();
        }
    };
    // 0 at the regular size, 1 at the label's width
    private final SpringTransition width = new SpringTransition(PRECISION, value -> {
        updateExtended();
        requestLayout();
    });
    private final SpringTransition label = new SpringTransition(PRECISION, this::fadeLabel);
    private final BooleanProperty collapsesOnScroll = new SimpleBooleanProperty(this, "collapsesOnScroll");
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);
    private IconButton toolbarButton;
    private FloatingActionButton railButton;
    private ScrollPane collapseScroll;
    private boolean material;

    private static final PseudoClass TITLED = PseudoClass.getPseudoClass("titled");
    private static final PseudoClass COLLAPSED = PseudoClass.getPseudoClass("collapsed");
    private static final double PRECISION = 0.001;
    private static final CssMetaData<FloatingActionButton, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(fab -> fab.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(Button.getClassCssMetaData(),
            SCHEME);

}
