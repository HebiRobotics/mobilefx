package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.Node;
import javafx.scene.control.TextField;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.Spring;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The search view of an active {@link SearchBar} on its root's sheet layer ("search-view"), which takes the bar's
 * row over while it shows. On Android Compose's ExpandedFullScreenSearchBar: the container ("container") from the
 * bar to the whole root, the field the view's top padding below the status bar, Compose's HorizontalDivider
 * ("divider") the bottom padding below it, and the results ("results") under that. On iOS UISearchController's
 * presentation with hidesNavigationBarDuringPresentation, measured on the iPhone 14 Pro, iOS 27: in a shell the
 * field goes up to the top of the bar below the status bar, the page goes up with it undimmed, and the bar's
 * color ("container") fills the screen above the page; the results controller ("results") shows below once
 * there is text, elsewhere the page stays live. Back, Escape and a navigation end the search. The bar's scopes
 * ("scopes") are UISearchBar's scope bar below the field on iOS and a row of filter chips above the results on
 * Android.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class SearchView extends Region implements LayerEntry {

    static SearchView show(SearchBarSkin skin) {
        var host = MobileRoot.host(MobileRoot.Layer.SHEET, skin.getSkinnable());
        // one still on its way out gives the row back first
        for (Node node : host.snapshot()) {
            if (node instanceof SearchView leaving && leaving.skin == skin) {
                leaving.finishMotion();
            }
        }
        var view = new SearchView(skin, host);
        MobileRoot.inheritStyle(view, skin.getSkinnable());
        host.show(view);
        // styled as it joins, as MobileRoot.setContent does, and its motion style decides its parts
        view.applyCss();
        view.appear();
        return view;
    }

    private SearchView(SearchBarSkin skin, MobileRoot.LayerRegion host) {
        this.skin = skin;
        this.control = skin.getSkinnable();
        this.host = host;
        getStyleClass().add("search-view");
        // the page under it takes the touches where it draws nothing, iOS's page while there are no results
        setPickOnBounds(false);
        container.getStyleClass().add("container");
        divider.getStyleClass().add("divider");
        results.getStyleClass().add("results");
        getChildren().addAll(container, divider, results);
        control.resultsProperty().addListener(resultsChanged);
        control.textProperty().addListener(resultsChanged);
        control.getScopes().addListener(scopesChanged);
        control.selectedScopeProperty().addListener(scopeSelected);
        progress.addListener(obs -> requestLayout());
        content.addListener(obs -> requestLayout());
    }

    // The bar's row with its field, which keeps the focus and its selection: TextInput leaves the keyboard up for
    // the node it is connected to when the focus comes back within the pulse. A search started by the app gets the
    // focus with the caret at the end, as Compose's focus on the first expansion.
    private void appear() {
        material = style.get() == Motion.Scheme.ANDROID;
        divider.setVisible(material);
        var editor = control.getEditor();
        boolean focused = editor.isFocused();
        int anchor = editor.getAnchor();
        int caret = editor.getCaretPosition();
        getChildren().add(skin.getRow());
        MobileTheme.showKeyboard(editor);
        if (focused) {
            editor.selectRange(anchor, caret);
        } else if (editor.isFocused()) {
            caretToEnd(editor);
        } else {
            // the window's focus comes later, e.g. for a search expanded before its window shows
            focusLater = new InvalidationListener() {
                @Override
                public void invalidated(Observable focus) {
                    if (editor.isFocused()) {
                        editor.focusedProperty().removeListener(this);
                        focusLater = null;
                        caretToEnd(editor);
                    }
                }
            };
            editor.focusedProperty().addListener(focusLater);
        }
        showResults();
        showScopes();
        // its clock starts in the layout, after the moved row and the new parts are styled and laid out in this pulse,
        // so its first frames do not skip ahead
        starting = motionTo(1, null);
        requestLayout();
    }

    // after TextFieldBehavior, which selects all later on a focus that a click did not give
    private static void caretToEnd(TextField editor) {
        Platform.runLater(() -> {
            if (editor.isFocused()) {
                editor.end();
            }
        });
    }

    /**
     * Ends the search, as back and a navigation do
     */
    @Override
    public void hide() {
        if (showing) {
            control.setExpanded(false);
        }
    }

    @Override
    public boolean isShowing() {
        return showing;
    }

    // whether a screen reader reads only it: Android's full screen, iOS's once its results cover the page
    boolean isModal() {
        return showing && (material || results.isVisible());
    }

    // from the skin once the bar is no longer expanded
    void dismiss() {
        if (!showing) {
            return;
        }
        showing = false;
        // the page underneath takes taps while the view is on its way out
        setMouseTransparent(true);
        animate(0, this::remove);
    }

    private void remove() {
        control.resultsProperty().removeListener(resultsChanged);
        control.textProperty().removeListener(resultsChanged);
        control.getScopes().removeListener(scopesChanged);
        control.selectedScopeProperty().removeListener(scopeSelected);
        if (focusLater != null) {
            control.getEditor().focusedProperty().removeListener(focusLater);
            focusLater = null;
        }
        results.getChildren().clear();
        lift(0);
        if (skin.getRow().getParent() == this) {
            skin.takeBack();
        }
        host.children().remove(this);
        // a focus on the results, e.g. their scroll pane's after a tap, would go to the bar's field, which selects all
        MobileRoot.returnFocus(host, null, style.get());
    }

    // UISearchController's segmented control on iOS, single-choice filter chips on Android, from two titles on
    private void showScopes() {
        if (scopes != null) {
            getChildren().remove(scopes);
            scopes = null;
            scopeGroup = null;
        }
        var titles = control.getScopes();
        if (titles.size() < 2) {
            return;
        }
        if (material) {
            var group = new ToggleGroup();
            // a tap on the selected chip keeps it, as the segmented control does
            group.selectedToggleProperty().addListener((obs, old, toggle) -> {
                if (toggle == null && old != null && old.getToggleGroup() == group) {
                    old.setSelected(true);
                }
            });
            var chips = new HBox();
            for (String title : titles) {
                var chip = new FilterChip(title);
                chip.setToggleGroup(group);
                chips.getChildren().add(chip);
            }
            scopeGroup = group;
            scopes = chips;
        } else {
            var segments = new SegmentedControl(titles.toArray(String[]::new));
            scopeGroup = segments.getToggleGroup();
            scopes = segments;
        }
        scopes.getStyleClass().add("scopes");
        getChildren().add(1, scopes);
        selectScope();
        var group = scopeGroup;
        group.selectedToggleProperty().addListener((obs, old, toggle) -> {
            if (toggle != null) {
                control.setSelectedScope(group.getToggles().indexOf(toggle));
            }
        });
    }

    private void selectScope() {
        int index = control.getSelectedScope();
        var toggles = scopeGroup == null ? List.<Toggle>of() : scopeGroup.getToggles();
        if (index >= 0 && index < toggles.size()) {
            toggles.get(index).setSelected(true);
        }
    }

    // Android's view on Compose's MotionScheme springs, SlowSpatial in and DefaultSpatial out
    // (rememberSearchBarState), with the Views scheme as Views' SearchView; iOS on UISearchController's spring, which
    // fades the view in place with Prefer Cross-Fade Transitions
    private void animate(double target, Runnable end) {
        var timeline = motionTo(target, end);
        if (timeline != null) {
            timeline.play();
        }
    }

    // the motion to play, null where there is none
    private Timeline motionTo(double target, Runnable end) {
        starting = null;
        if (motion != null) {
            motion.stop();
            motion = null;
        }
        motionEnd = end;
        if (!Motion.isOn(this)) {
            progress.set(target);
            content.set(target);
            finishMotion();
            return null;
        }
        boolean in = target == 1;
        fades = !material && Motion.isCrossFade(this);
        Spring spring = material ? (in ? Motion.Token.SLOW_SPATIAL : Motion.Token.DEFAULT_SPATIAL).spring(scheme.get(), this) : Motion.isReduced(this) ? Motion.SEARCH_REDUCED : Motion.SEARCH;
        eased = spring == null;
        Timeline timeline;
        if (eased) {
            var contentFrom = new KeyFrame(in ? Motion.SEARCH_VIEW_CONTENT_DELAY : Duration.ZERO, new KeyValue(content, content.get()));
            var contentTo = new KeyFrame(in ? Motion.SEARCH_VIEW_CONTENT_DELAY.add(Motion.SEARCH_VIEW_CONTENT_IN) : Motion.SEARCH_VIEW_CONTENT_OUT,
                    new KeyValue(content, target, Interpolator.LINEAR));
            var move = new KeyFrame(in ? Motion.SEARCH_VIEW_SHOW : Motion.SEARCH_VIEW_HIDE,
                    new KeyValue(progress, target, in ? Motion.FAST_OUT_SLOW_IN : BACKWARDS_FAST_OUT_SLOW_IN));
            timeline = new Timeline(contentFrom, contentTo, move);
        } else {
            timeline = new Timeline(new KeyFrame(Motion.duration(spring), new KeyValue(progress, target, Motion.curve(spring))));
        }
        motion = timeline;
        timeline.setOnFinished(e -> finishMotion());
        return timeline;
    }

    // jumps a running motion to its end
    void finishMotion() {
        starting = null;
        if (motion != null) {
            motion.stop();
            motion = null;
        }
        progress.set(showing ? 1 : 0);
        content.set(progress.get());
        var end = motionEnd;
        motionEnd = null;
        if (end != null) {
            end.run();
        }
    }

    // Compose's content shows while the bar is expanded, UIKit's results controller once there is text
    private void showResults() {
        var shown = control.getResults();
        if (shown == null) {
            results.getChildren().clear();
        } else {
            results.getChildren().setAll(shown);
        }
        results.setVisible(shown != null && (material || !control.getText().isEmpty()));
    }

    @Override
    protected void layoutChildren() {
        place();
        if (starting != null) {
            var timeline = starting;
            starting = null;
            timeline.play();
        }
    }

    private void place() {
        var row = skin.getRow();
        if (row.getParent() != this) {
            return;
        }
        double width = getWidth();
        double height = getHeight();
        // where the view is on its way, or with cross-fade at once where it goes
        // UIKit's spring overshoots, Compose's container must not
        double shown = fades ? (showing ? 1 : 0) : material ? Math.max(0, Math.min(1, progress.get())) : progress.get();
        double alpha = eased ? content.get() : Math.max(0, Math.min(1, progress.get()));
        var safe = Shell.safeArea(control);
        double top = safe == null ? 0 : safe.getTop();
        var root = MobileRoot.of(this);
        double bottom = height - (root == null ? 0 : root.getKeyboardOverlap());
        double rowHeight = snapSizeY(row.prefHeight(-1));
        // the row's place in the bar, as the page has it without the lift
        var bar = sceneToLocal(control.localToScene(control.getLayoutBounds()));
        double fromX = bar.getMinX() + control.snappedLeftInset();
        double fromY = bar.getMinY() + control.snappedTopInset() - (lifted == null ? 0 : lifted.getTranslateY());
        double fromWidth = bar.getWidth() - control.snappedLeftInset() - control.snappedRightInset();
        if (material) {
            double x = lerp(fromX, 0, shown);
            double y = lerp(fromY, 0, shown);
            double w = lerp(fromWidth, width, shown);
            double h = lerp(rowHeight, height, shown);
            // Compose's SearchBarCornerRadius, half the field's height, down to the full screen's none
            double arc = rowHeight * (1 - shown);
            placeContainer(x, y, w, h, arc);
            double rowY = y + (top + snappedTopInset()) * shown;
            row.resizeRelocate(x, rowY, w, rowHeight);
            double dividerY = rowY + rowHeight + snappedBottomInset() * shown;
            double dividerHeight = snapSizeY(divider.prefHeight(-1));
            divider.resizeRelocate(x, dividerY, w, dividerHeight);
            divider.setOpacity(alpha);
            double resultsY = dividerY + dividerHeight;
            if (scopes != null) {
                double scopesHeight = snapSizeY(scopes.prefHeight(w));
                scopes.resizeRelocate(x, resultsY, w, scopesHeight);
                scopes.setOpacity(alpha);
                resultsY += scopesHeight;
            }
            results.resizeRelocate(x, resultsY, w, Math.max(0, Math.min(y + h, bottom) - resultsY));
        } else {
            var shell = Shell.of(control);
            var page = shell == null ? null : shell.pageOf(control);
            // the tab bar stays over UIKit's results
            if (shell != null && shell.getCurrentPage() != null) {
                bottom = Math.min(bottom, height - shell.getCurrentPage().getContentInset());
            }
            double toY = page == null ? fromY : top + snappedTopInset();
            double rowY = lerp(fromY, toY, shown);
            lift(page, rowY - fromY);
            row.resizeRelocate(fromX, rowY, fromWidth, rowHeight);
            double headerBottom = rowY + rowHeight + snappedBottomInset();
            if (scopes != null) {
                double scopesHeight = snapSizeY(scopes.prefHeight(fromWidth));
                scopes.resizeRelocate(fromX, headerBottom, fromWidth, scopesHeight);
                scopes.setOpacity(alpha);
                headerBottom += scopesHeight + snappedBottomInset();
            }
            placeContainer(0, 0, width, headerBottom, 0);
            container.setVisible(page != null);
            container.setOpacity(alpha);
            results.resizeRelocate(0, headerBottom, width, Math.max(0, bottom - headerBottom));
        }
        results.setOpacity(alpha);
    }

    private void placeContainer(double x, double y, double width, double height, double arc) {
        container.setX(x);
        container.setY(y);
        container.setWidth(width);
        container.setHeight(height);
        container.setArcWidth(arc);
        container.setArcHeight(arc);
    }

    // the shell's page under iOS's header by the field's way up, negative
    private void lift(Node page, double translateY) {
        if (lifted != null && lifted != page) {
            lift(lifted, Shell.of(lifted), 0);
        }
        lifted = page;
        if (page != null) {
            lift(page, Shell.of(page), translateY);
        }
    }

    private static void lift(Node page, Shell shell, double translateY) {
        if (shell != null) {
            shell.lift(page, translateY);
        } else {
            page.setTranslateY(translateY);
        }
    }

    private void lift(double translateY) {
        lift(lifted, translateY);
    }

    private static double lerp(double from, double to, double fraction) {
        return from + (to - from) * fraction;
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    private final SearchBarSkin skin;
    private final SearchBar control;
    // the root's layer, whose size is the screen's
    private final MobileRoot.LayerRegion host;
    private final Rectangle container = new Rectangle();
    private final Region divider = new Region();
    private final StackPane results = new StackPane();
    private final InvalidationListener resultsChanged = obs -> showResults();
    private final InvalidationListener scopesChanged = obs -> showScopes();
    private final InvalidationListener scopeSelected = obs -> selectScope();
    // null below two titles
    private Region scopes;
    private ToggleGroup scopeGroup;
    private final StyleableObjectProperty<Motion.Scheme> style = Motion.styleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);
    private boolean showing = true;
    private boolean material;
    // 0 the bar where it is, 1 the view expanded
    private final DoubleProperty progress = new SimpleDoubleProperty();
    // the divider's and the results' alpha with Views' timings under the Views scheme
    private final DoubleProperty content = new SimpleDoubleProperty();
    private boolean eased;
    private boolean fades;
    // on the way in or out, also for the tests
    Animation motion;
    // the way in until the first layout starts it
    private Timeline starting;
    private Runnable motionEnd;
    // the shell's page that iOS's header lifted, null for none
    private Node lifted;
    // the caret's move once the window gives the field its focus, until then or until the view goes
    private InvalidationListener focusLater;

    // Views' ReversableAnimatedValueInterpolator: the hide plays the show's curve backwards
    private static final Interpolator BACKWARDS_FAST_OUT_SLOW_IN = new Interpolator() {
        @Override
        protected double curve(double t) {
            return 1 - Motion.FAST_OUT_SLOW_IN.interpolate(0.0, 1.0, 1 - t);
        }
    };

    private static final CssMetaData<SearchView, Motion.Scheme> MOTION = Motion.styleMetaData(view -> view.style);
    private static final CssMetaData<SearchView, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(view -> view.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(Region.getClassCssMetaData());
        list.add(MOTION);
        list.add(SCHEME);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
