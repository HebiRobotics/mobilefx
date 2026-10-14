package us.hebi.graalvm.mobile.controls;

import javafx.beans.binding.Bindings;
import javafx.css.PseudoClass;
import javafx.geometry.HPos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * App bar of a page: optional navigation button, title and action buttons. The contextual state
 * turns it into the selection bar ("3 selected") in the accent color. A medium or large title
 * sits on top of the page's scrolling content and collapses into the bar's own title as it scrolls.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class TopBar extends HBox {

    /**
     * SMALL is the title in the bar. MEDIUM and LARGE are Material 3's medium and large top app bars on
     * Android and both UINavigationBar's large title on iOS, which has one size.
     */
    public enum TitleSize {SMALL, MEDIUM, LARGE}

    public TopBar(String title) {
        getStyleClass().add("top-bar");
        this.title.setText(title);
        this.title.getStyleClass().add("title");
        largeTitleText.textProperty().bind(this.title.textProperty());
        column.getStyleClass().add("large-title-content");
        setTitleSize(TitleSize.SMALL);
        largeTitle.localToSceneTransformProperty().addListener(obs -> collapse());
        largeTitle.heightProperty().addListener(obs -> collapse());
        this.title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(this.title, Priority.ALWAYS);
        this.title.alignmentProperty().addListener(obs -> requestLayout());
        navigation.getStyleClass().add("navigation");
        actions.getStyleClass().add("actions");
        // the title truncates, the buttons keep their size
        navigation.setMinWidth(Region.USE_PREF_SIZE);
        actions.setMinWidth(Region.USE_PREF_SIZE);
        getChildren().addAll(navigation, this.title, actions);
    }

    /**
     * Back or close on the left, null for none
     */
    public TopBar setNavigation(Node button) {
        if (button == null) {
            navigation.getChildren().clear();
        } else {
            navigation.getChildren().setAll(button);
        }
        return this;
    }

    // null for none
    Node getNavigation() {
        return navigation.getChildren().isEmpty() ? null : navigation.getChildren().get(0);
    }

    public TopBar setActions(Node... buttons) {
        actions.getChildren().setAll(buttons);
        if (fabAction != null) {
            actions.getChildren().add(fabAction);
        }
        return this;
    }

    // the page's FAB as the last action on iOS, from the shell
    void setFabAction(Node button) {
        actions.getChildren().remove(fabAction);
        fabAction = button;
        if (button != null) {
            actions.getChildren().add(button);
        }
    }

    public void setTitle(String text) {
        title.setText(text);
    }

    /**
     * Takes effect when the page shows next, and only for a page whose content is a ScrollPane. Its
     * content, also one set later, then gets wrapped in a VBox ("large-title-content") below the title.
     */
    public TopBar setTitleSize(TitleSize size) {
        titleSize = size;
        largeTitle.getStyleClass().setAll("large-title", size.name().toLowerCase());
        largeTitle.setManaged(size != TitleSize.SMALL);
        collapse();
        return this;
    }

    public TitleSize getTitleSize() {
        return titleSize;
    }

    // The large title on top of the page's scroll content, once, from the shell
    void collapseWith(ScrollPane scroll) {
        if (titleSize == TitleSize.SMALL || this.scroll != null) {
            return;
        }
        this.scroll = scroll;
        scroll.contentProperty().addListener(obs -> wrap());
        wrap();
        Scrolling.install(scroll).onRest(this::rest);
    }

    // UINavigationBar's large title shows whole or not at all once the page rests
    private double rest(double offset) {
        double height = largeTitle.getHeight();
        if (scroll.getContent() != column || offset <= 0 || offset >= height) {
            return offset;
        }
        return offset < height * SNAP_FRACTION ? 0 : height;
    }

    // a new content of the page goes below the title as well, the column itself stays
    private void wrap() {
        var content = scroll.getContent();
        if (content == null || content == column) {
            return;
        }
        VBox.setVgrow(content, Priority.ALWAYS);
        column.getChildren().setAll(largeTitle, content);
        scroll.setContent(column);
        collapse();
    }

    // The large title scrolls with the content, also past the top, and the bar's own title fades in over
    // the second half of its way under the bar. Each shows to a screen reader only while it shows.
    private void collapse() {
        double height = largeTitle.getHeight();
        if (scroll == null || titleSize == TitleSize.SMALL || scroll.getContent() != column) {
            largeTitle.setVisible(false);
            showTitle(1);
            return;
        }
        // through the property, which listens again only once it was read
        var top = largeTitle.getLocalToSceneTransform().transform(0, 0);
        double offset = scroll.snappedTopInset() - scroll.sceneToLocal(top).getY();
        largeTitle.setVisible(height <= 0 || offset < height);
        showTitle(height <= 0 ? 0 : Math.max(0, Math.min(1, (offset / height - FADE_START) / (1 - FADE_START))));
    }

    private void showTitle(double opacity) {
        title.setOpacity(opacity);
        title.setVisible(opacity > 0);
    }

    Region getLargeTitle() {
        return largeTitle;
    }

    /**
     * Another bar in this one's row, e.g. the module's beside the devices list, while this bar keeps
     * the given width. Null for none.
     */
    public void setDetail(TopBar detail, double width) {
        title.prefWidthProperty().unbind();
        if (detail == null) {
            title.setPrefWidth(Region.USE_COMPUTED_SIZE);
            HBox.setHgrow(title, Priority.ALWAYS);
            getChildren().setAll(navigation, title, actions);
            return;
        }
        title.prefWidthProperty().bind(Bindings.createDoubleBinding(
                () -> width - snappedLeftInset() - navigation.getWidth() - actions.getWidth(),
                insetsProperty(), navigation.widthProperty(), actions.widthProperty()));
        HBox.setHgrow(title, Priority.NEVER);
        HBox.setHgrow(detail, Priority.ALWAYS);
        getChildren().setAll(navigation, title, actions, detail);
    }

    /**
     * A centered title (iOS) sits in the middle of the bar like UINavigationBar's, it moves aside or
     * truncates only where the buttons would cover it
     */
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        if (title.getAlignment().getHpos() != HPos.CENTER || getChildren().size() != 3) {
            title.setTranslateX(0);
            return;
        }
        double left = navigation.getLayoutX() + navigation.getWidth();
        double right = actions.getLayoutX();
        double width = Math.min(title.prefWidth(-1), right - left);
        double center = snappedLeftInset() + (getWidth() - snappedLeftInset() - snappedRightInset()) / 2;
        double x = Math.max(left, Math.min(center - width / 2, right - width));
        // A managed child that is moved off HBox's place asks the bar for its next layout (Node.layoutX),
        // which HBox then moves back: a layout on every pulse. A translation asks for none.
        title.resize(snapSizeX(width), title.getHeight());
        title.setTranslateX(snapPositionX(x) - title.getLayoutX());
    }

    public void setContextual(boolean value) {
        pseudoClassStateChanged(CONTEXTUAL, value);
    }

    private final StackPane navigation = new StackPane();
    private final Label title = new Label();
    private final HBox actions = new HBox();
    private Node fabAction;
    private final Label largeTitleText = new Label();
    private final StackPane largeTitle = new StackPane(largeTitleText);
    private final VBox column = new VBox();
    private TitleSize titleSize;
    private ScrollPane scroll;

    private static final PseudoClass CONTEXTUAL = PseudoClass.getPseudoClass("contextual");
    // of the large title's height under the bar before the bar's title starts to show
    private static final double FADE_START = 0.5;
    // of the large title's height under the bar from which it collapses at rest, not measured: UIKit's goes back
    // after a held drag of 30 pt, which scrolls 20 of its 52 pt
    private static final double SNAP_FRACTION = 0.5;

}
