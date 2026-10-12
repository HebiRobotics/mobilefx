package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/**
 * Root of the app: bottom tabs for destinations, a page stack per tab, and an overlay for bottom
 * sheets. A pushed page slides in from the right and back reverses it, a tab fades in, and
 * sheets slide up over a fading scrim and can be dragged down, each as the platform moves its
 * own (see {@link Motion}). The new page is current and takes input from the first pulse, the
 * slide only moves it into place, and the next navigation finishes a running slide first. So
 * there is no view lifecycle that a fast switch could interrupt (the Glisten NPE in
 * View.onHidden on a detached scene). From the medium width on, Android shows the tabs on Material's
 * navigation rail at the left instead, and an optional {@link NavigationDrawer} holds more destinations.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class Shell extends StackPane {

    /**
     * Material's window size classes, which also match the iPad's compact and regular widths
     */
    public enum WidthClass {COMPACT, MEDIUM, EXPANDED}

    // NEXT and PREVIOUS replace a page by a sibling from the right or the left
    private enum Move {NONE, FADE, FORWARD, BACK, NEXT, PREVIOUS}

    public Shell() {
        getStyleClass().add("shell");
        frame.getStyleClass().add("frame");
        pages.getStyleClass().add("pages");
        frame.setCenter(pages);
        tabBar.getStyleClass().add("tab-bar");
        frame.setBottom(tabBar);
        rail.getStyleClass().add("rail");
        railFab.getStyleClass().add("fab-slot");
        railItems.getStyleClass().add("items");
        rail.getChildren().addAll(railFab, railItems);
        setBarVisible(rail, false);
        frame.setLeft(rail);
        overlay.getStyleClass().add("overlay");
        overlay.setVisible(false);
        getChildren().addAll(frame, overlay);
        // slides stay inside, e.g. out of the side insets of a phone in landscape
        var pagesClip = new Rectangle();
        pagesClip.widthProperty().bind(pages.widthProperty());
        pagesClip.heightProperty().bind(pages.heightProperty());
        pages.setClip(pagesClip);
        pageDim.getStyleClass().add("page-dim");
        pageDim.setMouseTransparent(true);
        // Android has its own back gesture
        if (!Motion.ANDROID) {
            pages.addEventFilter(MouseEvent.MOUSE_PRESSED, this::edgePressed);
            pages.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::edgeDragged);
            pages.addEventFilter(MouseEvent.MOUSE_RELEASED, this::edgeReleased);
        }
        pages.addEventFilter(MouseEvent.MOUSE_PRESSED, this::drawerEdgePressed);
        pages.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::drawerEdgeDragged);
        pages.addEventFilter(MouseEvent.MOUSE_RELEASED, this::drawerEdgeReleased);
        compact.addListener((obs, old, value) -> {
            pseudoClassStateChanged(COMPACT, value);
            applyChrome();
        });
        compact.bind(heightProperty().lessThan(COMPACT_HEIGHT));
        safeArea.addListener((obs, old, insets) -> applyChrome());
        // the FAB or its action in a bar, as the stylesheet's platform
        motion.addListener(obs -> applyChrome());
        keyboard.addListener(obs -> applyKeyboard());
        heightProperty().addListener(obs -> applyKeyboard());
        widthProperty().addListener(obs -> widthClass.set(getWidth() >= EXPANDED_WIDTH ? WidthClass.EXPANDED
                : getWidth() >= MEDIUM_WIDTH ? WidthClass.MEDIUM : WidthClass.COMPACT));
        widthClass.addListener((obs, old, value) -> {
            pseudoClassStateChanged(MEDIUM, value == WidthClass.MEDIUM);
            pseudoClassStateChanged(EXPANDED, value == WidthClass.EXPANDED);
            applyChrome();
        });

        // Escape goes back, Android's system back comes through MobilePlatform's back handler. On the
        // scene, since without a focus owner the key event targets the scene and never reaches the root.
        // A popup gets Escape before the scene, so a filter on each popup turns it into one back.
        sceneProperty().addListener((obs, previous, scene) -> {
            if (previous != null) {
                previous.removeEventFilter(KeyEvent.KEY_RELEASED, backKey);
                Window.getWindows().removeListener(popups);
                Window.getWindows().forEach(window -> window.removeEventFilter(KeyEvent.ANY, popupKey));
            }
            if (scene != null) {
                scene.addEventFilter(KeyEvent.KEY_RELEASED, backKey);
                Window.getWindows().addListener(popups);
            }
        });
    }

    private void onWindowsChanged(ListChangeListener.Change<? extends Window> change) {
        while (change.next()) {
            for (Window window : change.getRemoved()) {
                window.removeEventFilter(KeyEvent.ANY, popupKey);
            }
            for (Window window : change.getAddedSubList()) {
                if (isOwnPopup(window)) {
                    window.addEventFilter(KeyEvent.ANY, popupKey);
                }
            }
        }
    }

    // Escape over a popup goes back like anywhere else, which hides the topmost popup
    private void onPopupKey(KeyEvent event) {
        if (event.getCode() != KeyCode.ESCAPE) {
            return;
        }
        if (event.getEventType() == KeyEvent.KEY_RELEASED) {
            back();
        }
        event.consume();
    }

    private void onKeyReleased(KeyEvent event) {
        if (event.getCode() == KeyCode.ESCAPE) {
            back();
            event.consume();
        } else if (event.getCode() == KeyCode.ENTER && event.getTarget() instanceof TextField) {
            // return or done on the phone's keyboard, which the mobile skins hide only when the field loses the focus
            requestFocus();
        }
    }

    public void addTab(String name, Icons icon, Page root) {
        var tab = new Tab(name, icon, root);
        // tapping the tab that is already showing goes back to its root, as on both platforms
        Gestures.install(tab.button).onTap(() -> {
            if (tab == current) {
                popToRoot();
            } else {
                select(tab);
            }
        });
        tabs.add(tab);
        (railShown ? railItems : tabBar).getChildren().add(tab.button);
        HBox.setHgrow(tab.button, Priority.ALWAYS);
        if (drawer != null) {
            root.getTopBar().setNavigation(menuButton());
        }
        if (current == null) {
            select(tab);
        }
    }

    public void select(String name) {
        select(tabs.stream()
                .filter(tab -> tab.name.equalsIgnoreCase(name))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no tab " + name)));
    }

    public void push(Page page) {
        closeOverlays();
        page.getTopBar().setNavigation(backButton());
        current.stack.push(page);
        show(page, Move.FORWARD);
    }

    /**
     * Swaps the top page for a sibling, e.g. the next module, which slides in from the side it comes from
     *
     * @param next true when it comes from the right
     */
    public void replace(Page page, boolean next) {
        closeOverlays();
        page.getTopBar().setNavigation(backButton());
        current.stack.pop();
        current.stack.push(page);
        show(page, next ? Move.NEXT : Move.PREVIOUS);
    }

    /**
     * Hides the topmost popup of a stock control, e.g. a ComboBox's list or a ContextMenu, cancels a
     * {@link SceneDialog} or keeps one that is not cancelable, closes a {@link Popover}, the drawer or a {@link SideSheet},
     * then a sheet, then lets the page handle it, then pops, then goes to the first tab. A {@link Snackbar}
     * stays, as Android's takes no back.
     *
     * @return false when there was nothing left to go back to
     */
    public boolean back() {
        if (hidePopup()) {
            return true;
        }
        for (Node child : getChildren()) {
            if (child instanceof SceneDialog dialog) {
                dialog.cancel();
                return true;
            }
        }
        for (Node child : getChildren()) {
            if (child instanceof Popover popover && popover.isShowing()) {
                popover.close();
                return true;
            }
        }
        for (Node child : getChildren()) {
            if (child instanceof SideSheet side && side.isShowing()) {
                side.close();
                return true;
            }
        }
        if (isSheetShowing()) {
            closeSheet();
            return true;
        }
        if (getCurrentPage().onBack()) {
            return true;
        }
        if (current.stack.size() > 1) {
            current.stack.pop();
            show(current.stack.peek(), Move.BACK);
            return true;
        }
        if (current != tabs.get(0)) {
            select(tabs.get(0));
            return true;
        }
        return false;
    }

    /**
     * Pops every tab to its root, e.g. after the device list was cleared
     */
    public void popToRoot() {
        closeOverlays();
        var move = current.stack.size() > 1 ? Move.BACK : Move.NONE;
        while (current.stack.size() > 1) {
            current.stack.pop();
        }
        show(current.stack.peek(), move);
    }

    public void showSheet(Region content) {
        showSheet(content, null);
    }

    /**
     * @param onClose runs when the sheet goes away, also when another sheet replaces it
     */
    public void showSheet(Region content, Runnable onClose) {
        finishSheetMotion();
        sheetClosed();
        // for the sheet's whole life, so its drag and close match how it came up
        sheetMaterial = isMaterial();
        var scrim = new Region();
        scrim.getStyleClass().add("scrim");
        Gestures.install(scrim).onTap(this::closeSheet);
        // scrolls when taller than the screen, e.g. the action sheet on a phone in landscape
        var scroll = new ScrollPane(content) {
            @Override
            protected double computePrefHeight(double width) {
                // the skin asks the content without a width, which counts a wrapped message as one line
                double contentWidth = Math.min(Shell.this.getWidth(), MAX_SHEET_WIDTH) - snappedLeftInset() - snappedRightInset();
                return snappedTopInset() + content.prefHeight(contentWidth) + snappedBottomInset();
            }

            @Override
            protected double computeMaxHeight(double width) {
                // as tall as the sheet, a fixed maximum would stretch it and leave the sheet at its top
                return Math.min(computePrefHeight(width), Shell.this.getHeight() * MAX_SHEET_HEIGHT);
            }
        };
        scroll.getStyleClass().add("sheet-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMaxWidth(MAX_SHEET_WIDTH);
        StackPane.setAlignment(scroll, Pos.BOTTOM_CENTER);
        Scrolling.Pull pull = new Scrolling.Pull() {

            @Override
            public void pulled(double pixels) {
                if (sheet != scroll) {
                    return;
                }
                if (sheetMotion != null) {
                    // caught on its way, the finger takes it from where it is
                    sheetMotion.stop();
                    sheetMotion = null;
                    sheetMotionEnd = null;
                    double down = sheetMaterial ? scroll.getTranslateY() : (1 - sheetProgress.getValue()) * sheetTravel(scroll);
                    caught = Math.max(0, down - pixels);
                }
                if (pixels == 0 && caught > 0) {
                    // the finger went back above where it caught the sheet and scrolls the content now
                    double down = caught;
                    caught = 0;
                    settle(down, 0);
                    return;
                }
                if (sheetMaterial) {
                    scroll.setTranslateY(pixels + caught);
                } else {
                    sheetProgress.set(1 - (pixels + caught) / sheetTravel(scroll));
                }
            }

            @Override
            public void released(double pixels, double pixelsPerSecond) {
                if (sheet != scroll) {
                    return;
                }
                double down = pixels + caught;
                caught = 0;
                if (down > scroll.getHeight() * DISMISS_FRACTION || pixelsPerSecond > DISMISS_VELOCITY) {
                    closeSheet(pixelsPerSecond);
                } else {
                    settle(down, pixelsPerSecond);
                }
            }

            // back up to where it shows, also the fade of a sheet that was caught while it came up
            private void settle(double down, double pixelsPerSecond) {
                if (sheetMaterial) {
                    var settle = Motion.settleDuration(down, pixelsPerSecond, getWidth(), getHeight());
                    playSheetMotion(() -> {
                        scrim.setOpacity(1);
                        scroll.setOpacity(1);
                        scroll.setTranslateY(0);
                    }, new Timeline(new KeyFrame(settle, new KeyValue(scroll.translateYProperty(), 0, Motion.QUINTIC_OUT),
                            new KeyValue(scroll.opacityProperty(), 1, Motion.QUINTIC_OUT),
                            new KeyValue(scrim.opacityProperty(), 1, Motion.QUINTIC_OUT))));
                } else {
                    var progress = sheetProgress;
                    springSheet(progress, 1, -pixelsPerSecond / sheetTravel(scroll), () -> progress.set(1));
                }
            }

            // [px] the sheet was already down when a finger caught it on its way
            double caught;

        };
        Scrolling.install(scroll).onPullDown(pull);
        // a sheet with a list of its own fits the screen, only the list scrolls
        if (content instanceof BottomSheet bottomSheet && bottomSheet.getScrollArea() != null) {
            scroll.setFitToHeight(true);
            Scrolling.install(bottomSheet.getScrollArea()).onPullDown(pull);
        }

        overlay.getChildren().setAll(scrim, scroll);
        overlay.setMouseTransparent(false);
        overlay.setVisible(true);
        sheet = scroll;
        sheetOnClose = onClose;
        applyChrome();
        navigations.set(navigations.get() + 1);

        if (sheetMaterial) {
            // the dialog's window comes up a little and fades in over its dim
            scrim.setOpacity(0);
            scroll.setOpacity(0);
            scroll.setTranslateY(getHeight() * SHEET_OPEN_SLIDE);
            playSheetMotion(() -> {
                scrim.setOpacity(1);
                scroll.setOpacity(1);
                scroll.setTranslateY(0);
            }, new Timeline(
                    new KeyFrame(Motion.SHEET_OPEN, new KeyValue(scroll.translateYProperty(), 0, Motion.ENTER),
                            new KeyValue(scroll.opacityProperty(), 1, Motion.ENTER)),
                    new KeyFrame(Motion.SCRIM_IN, new KeyValue(scrim.opacityProperty(), 1))));
        } else {
            var progress = new SpringTransition(SHEET_PRECISION, value -> placeSheet(scroll, scrim, value));
            sheetProgress = progress;
            progress.set(0);
            springSheet(progress, 1, 0, () -> progress.set(1));
        }
    }

    public void closeSheet() {
        closeSheet(Double.NaN);
    }

    /**
     * @param fingerPixelsPerSecond downward at the release of a drag, NaN without one
     */
    private void closeSheet(double fingerPixelsPerSecond) {
        if (sheet == null) {
            return;
        }
        var closing = sheet;
        sheet = null;
        navigations.set(navigations.get() + 1);
        // the page underneath takes taps while the sheet is on its way out
        overlay.setMouseTransparent(true);
        var scrim = overlay.getChildren().get(0);
        if (sheetMotion != null) {
            sheetMotion.stop();
            sheetMotion = null;
        }
        boolean dragged = !Double.isNaN(fingerPixelsPerSecond);
        if (!sheetMaterial) {
            // from where it is with the speed it has, e.g. while still coming up
            var progress = sheetProgress;
            springSheet(progress, 0, dragged ? -fingerPixelsPerSecond / sheetTravel(closing) : progress.getVelocity(), this::removeOverlay);
        } else if (dragged) {
            // the sheet settles out of the screen while the dialog's dim fades
            var settle = Motion.settleDuration(closing.getHeight() - closing.getTranslateY(), fingerPixelsPerSecond, getWidth(), getHeight());
            playSheetMotion(this::removeOverlay, new Timeline(
                    new KeyFrame(settle, new KeyValue(closing.translateYProperty(), closing.getHeight(), Motion.QUINTIC_OUT)),
                    new KeyFrame(Motion.SCRIM_OUT, new KeyValue(scrim.opacityProperty(), 0))));
        } else {
            playSheetMotion(this::removeOverlay, new Timeline(
                    new KeyFrame(Motion.SHEET_CLOSE, new KeyValue(closing.opacityProperty(), 0, Motion.SHEET_CLOSING),
                            new KeyValue(closing.translateYProperty(), closing.getTranslateY() + getHeight() * SHEET_CLOSE_SLIDE, Motion.SHEET_CLOSING)),
                    new KeyFrame(Motion.SCRIM_OUT, new KeyValue(scrim.opacityProperty(), 0))));
        }
        sheetClosed();
    }

    public boolean isSheetShowing() {
        return sheet != null;
    }

    /**
     * Destinations beyond the tabs in a modal drawer, opened by a menu button on the top bar of each
     * tab's first page and by a swipe from the start edge there. Null for none.
     */
    public void setDrawer(NavigationDrawer drawer) {
        this.drawer = drawer;
        for (Tab tab : tabs) {
            tab.stack.getLast().getTopBar().setNavigation(drawer == null ? null : menuButton());
        }
    }

    public NavigationDrawer getDrawer() {
        return drawer;
    }

    /**
     * Slides the drawer in, in place of a sheet
     */
    public void openDrawer() {
        if (drawer != null) {
            closeSheet();
            drawer.show(this);
        }
    }

    /**
     * Hides the tab bar or bottom bar and the app bar of the current page, e.g. for a full screen plot. Comes back
     * with the next navigation. A {@link Page#isFullScreen()} page never shows the tab bar.
     */
    public void setChromeVisible(boolean visible) {
        if (chromeVisible == visible) {
            return;
        }
        chromeVisible = visible;
        applyChrome();
    }

    /**
     * The edges covered by the status bar or notch and the home indicator in scene px, from the
     * platform. Empty leaves the paddings to _controls.scss, whose :ios rules hold the iPhone 14 Pro values.
     */
    public ObjectProperty<Insets> safeAreaProperty() {
        return safeArea;
    }

    /**
     * Moves an open sheet and the bottom of the pages above the keyboard, in step with the system's
     * own animation, and scrolls the focused field into view
     *
     * @param height [px] the keyboard's overlap of the shell from its bottom edge, 0 when it hides
     */
    public void setKeyboard(double height, Duration duration, Interpolator curve) {
        if (keyboardMotion != null) {
            keyboardMotion.stop();
            keyboardMotion = null;
        }
        if (!Motion.isOn(this) || duration.lessThanOrEqualTo(Duration.ZERO)) {
            keyboard.set(height);
            return;
        }
        keyboardMotion = new Timeline(new KeyFrame(duration, new KeyValue(keyboard, height, curve)));
        keyboardMotion.setOnFinished(e -> finishKeyboardMotion());
        keyboardMotion.play();
    }

    /**
     * [px] how far the keyboard covers the shell right now, also during its animation
     */
    public double getKeyboard() {
        return keyboard.get();
    }

    /**
     * True for a phone in landscape, where the bars get slimmer
     */
    public ReadOnlyBooleanProperty compactProperty() {
        return compact.getReadOnlyProperty();
    }

    /**
     * COMPACT for phones, MEDIUM for small tablets in portrait, EXPANDED for tablets in landscape and
     * large ones in portrait. Also :medium and :expanded for _controls.scss.
     */
    public ReadOnlyObjectProperty<WidthClass> widthClassProperty() {
        return widthClass.getReadOnlyProperty();
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // pages and sheets move by -mobile-motion, the edge swipe and the back key stay with the system
    private boolean isMaterial() {
        return motion.get() == Motion.Style.ANDROID;
    }

    /**
     * Jumps every running slide and fade to its end, e.g. before the harness looks at the screen
     */
    public void finishTransitions() {
        finishPageMotion();
        finishSheetMotion();
        finishKeyboardMotion();
        for (Animation animation : List.copyOf(animations)) {
            animation.jumpTo(animation.getTotalDuration());
            animation.stop();
        }
        animations.clear();
        if (Motion.isOn(this)) {
            // a style pass without the transitions sets their end values
            var reducedMotion = getScene().getPreferences().reducedMotionProperty();
            Boolean preference = reducedMotion.get();
            reducedMotion.set(true);
            applyCss();
            reducedMotion.set(preference);
        }
    }

    /**
     * Plays a small animation within a page, e.g. a row fading in, that finishTransitions can end.
     * Also one that is already running, e.g. a spring, which leaves once it finishes or stops.
     */
    public void play(Animation animation) {
        animations.add(animation);
        animation.statusProperty().addListener(new ChangeListener<>() {
            @Override
            public void changed(ObservableValue<? extends Animation.Status> status, Animation.Status before, Animation.Status now) {
                if (now == Animation.Status.STOPPED) {
                    animations.remove(animation);
                    status.removeListener(this);
                }
            }
        });
        animation.play();
    }

    /**
     * The back button of a top bar, a chevron on iOS and Material's arrow on Android
     */
    public IconButton backButton() {
        var icon = getPseudoClassStates().contains(ANDROID) ? Icons.ARROW_BACK : Icons.BACK;
        return new IconButton(icon, this::back);
    }

    private IconButton menuButton() {
        return new IconButton(Icons.MENU, this::openDrawer);
    }

    public Page getCurrentPage() {
        return currentPage.get();
    }

    public ReadOnlyObjectProperty<Page> currentPageProperty() {
        return currentPage.getReadOnlyProperty();
    }

    public String getCurrentTab() {
        return current.name;
    }

    /**
     * Counts every page or sheet change, which lets the harness tell when a tap navigated
     */
    public ReadOnlyIntegerProperty navigationsProperty() {
        return navigations.getReadOnlyProperty();
    }

    private void select(Tab tab) {
        closeOverlays();
        if (current != null) {
            current.button.pseudoClassStateChanged(SELECTED, false);
            current.button.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
        }
        current = tab;
        tab.button.pseudoClassStateChanged(SELECTED, true);
        tab.button.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
        show(tab.stack.peek(), Move.FADE);
    }

    private void show(Page page, Move move) {
        var previous = currentPage.get();
        if (previous == page) {
            return;
        }
        cancelEdgeSwipe();
        finishPageMotion();
        leave(previous);

        var view = createView(page);
        var outgoing = shownView;
        shownView = view;
        double width = pages.getWidth();
        if (move == Move.NONE || !Motion.isOn(this) || outgoing == null || width <= 0) {
            pages.getChildren().setAll(view);
        } else if (move == Move.FADE && isMaterial()) {
            // fade through, the old tab only shows for a moment and takes no taps
            outgoing.setMouseTransparent(true);
            pages.getChildren().add(view);
            view.setOpacity(0);
            view.setScaleX(FADE_THROUGH_SCALE);
            view.setScaleY(FADE_THROUGH_SCALE);
            playPageMotion(view, new Timeline(
                    new KeyFrame(Motion.FADE_THROUGH_OUT, new KeyValue(outgoing.opacityProperty(), 0, Motion.EXIT)),
                    new KeyFrame(Motion.AXIS_FADE_IN_DELAY, new KeyValue(view.opacityProperty(), 0)),
                    new KeyFrame(Motion.AXIS_FADE_IN_DELAY.add(Motion.FADE_THROUGH_IN), new KeyValue(view.opacityProperty(), 1, Motion.ENTER)),
                    new KeyFrame(Motion.AXIS, new KeyValue(view.scaleXProperty(), 1, Motion.EMPHASIZED),
                            new KeyValue(view.scaleYProperty(), 1, Motion.EMPHASIZED))));
        } else if (move == Move.FADE) {
            // only the new tab moves, so it takes taps right away
            pages.getChildren().setAll(view);
            view.setOpacity(0);
            playPageMotion(view, new Timeline(new KeyFrame(Motion.MEDIUM, new KeyValue(view.opacityProperty(), 1, Motion.ENTER))));
        } else if (isMaterial()) {
            // shared axis X, both pages move a little and the new one fades in over the old one
            double side = move == Move.FORWARD || move == Move.NEXT ? AXIS_SLIDE : -AXIS_SLIDE;
            outgoing.setMouseTransparent(true);
            pages.getChildren().add(view);
            view.setTranslateX(side);
            view.setOpacity(0);
            playPageMotion(view, new Timeline(
                    new KeyFrame(Motion.AXIS_FADE_OUT, new KeyValue(outgoing.opacityProperty(), 0, Motion.EXIT)),
                    new KeyFrame(Motion.AXIS_FADE_IN_DELAY, new KeyValue(view.opacityProperty(), 0)),
                    new KeyFrame(Motion.AXIS_FADE_IN_DELAY.add(Motion.AXIS_FADE_IN), new KeyValue(view.opacityProperty(), 1, Motion.ENTER)),
                    new KeyFrame(Motion.AXIS, new KeyValue(view.translateXProperty(), 0, Motion.EMPHASIZED),
                            new KeyValue(outgoing.translateXProperty(), -side, Motion.EMPHASIZED))));
        } else {
            outgoing.setMouseTransparent(true);
            slide(move, view, outgoing, 0);
            // the page that moves on top covers the other one, which darkens under it
            if (move == Move.BACK) {
                pages.getChildren().addAll(0, List.of(view, pageDim));
            } else if (move == Move.FORWARD) {
                pages.getChildren().addAll(pageDim, view);
            } else {
                pages.getChildren().add(view);
            }
            springPages(move, view, outgoing, Motion.PAGE, 0, 0, true);
        }
        arrive(page);
    }

    // a navigation takes the popover, side sheet or sheet of the page it leaves with it
    private void closeOverlays() {
        for (Node child : List.copyOf(getChildren())) {
            if (child instanceof Popover popover) {
                popover.close();
            } else if (child instanceof SideSheet side) {
                side.close();
            }
        }
        closeSheet();
    }

    private void leave(Page previous) {
        if (previous != null) {
            previous.onHide();
            setBarVisible(previous.getTopBar(), true);
            chromeVisible = true;
        }
    }

    private void arrive(Page page) {
        currentPage.set(page);
        applyChrome();
        navigations.set(navigations.get() + 1);
        page.onShow();
    }

    private static VBox createView(Page page) {
        var content = page.getContent();
        if (content instanceof ScrollPane scroll) {
            page.getTopBar().collapseWith(scroll);
        }
        var fab = page.getFab();
        if (fab != null && page.getBottomBar() != null) {
            page.getBottomBar().setFab(fab);
        } else if (fab != null) {
            StackPane.setAlignment(fab, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(fab, new Insets(FAB_MARGIN));
            var area = new StackPane(content, fab);
            area.setAlignment(Pos.TOP_LEFT);
            content = area;
            page.getTopBar().setFabAction(fab.toolbarButton());
        }
        var view = new VBox(page.getTopBar(), content);
        view.getStyleClass().add("page");
        VBox.setVgrow(content, Priority.ALWAYS);
        return view;
    }

    /* iOS edge swipe back, from the left edge and never over a control that follows a finger itself */

    private void edgePressed(MouseEvent event) {
        if (edgeUnder != null) {
            // a swipe whose release never came, e.g. the app went to the background under the finger
            settleEdgeSwipe();
        }
        edgeStart = null;
        if (event.getButton() != MouseButton.PRIMARY || !Motion.isOn(this) || current.stack.size() < 2 || isSheetShowing()
                || pages.sceneToLocal(event.getSceneX(), event.getSceneY()).getX() > EDGE_WIDTH
                || Drag.isWithin(event.getPickResult().getIntersectedNode())) {
            return;
        }
        edgeStart = new Point2D(event.getSceneX(), event.getSceneY());
    }

    private void edgeDragged(MouseEvent event) {
        if (edgeStart == null) {
            return;
        }
        double x = event.getSceneX();
        if (edgeUnder == null) {
            if (edgeStart.distance(x, event.getSceneY()) <= Gestures.TOUCH_SLOP) {
                return;
            }
            if (x - edgeStart.getX() <= Math.abs(event.getSceneY() - edgeStart.getY())) {
                edgeStart = null;
                return;
            }
            // not consumed, so a row or button under the finger sees it leave the touch slop and lets go,
            // and a scroller or swipe row under it forgets the press before it would start to follow
            Event.fireEvent(event.getTarget(), new Event(Gestures.CANCELED));
            startEdgeSwipe(x);
            return;
        }
        event.consume();
        long now = System.nanoTime();
        if (now > edgeNanos) {
            edgeVelocity = (x - edgeX) / ((now - edgeNanos) * 1E-9);
        }
        edgeX = x;
        edgeNanos = now;
        // the page follows the finger from where the swipe started
        slide(Move.BACK, edgeUnder, shownView, (x - edgeOrigin) / pages.getWidth());
    }

    private void startEdgeSwipe(double x) {
        finishPageMotion();
        var under = current.stack.stream().skip(1).findFirst().orElseThrow();
        edgeUnder = createView(under);
        edgeOrigin = x;
        edgeX = x;
        edgeNanos = System.nanoTime();
        edgeVelocity = 0;
        pages.getChildren().addAll(0, List.of(edgeUnder, pageDim));
        slide(Move.BACK, edgeUnder, shownView, 0);
    }

    private void edgeReleased(MouseEvent event) {
        if (edgeStart == null || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        edgeStart = null;
        if (edgeUnder == null) {
            return;
        }
        event.consume();
        settleEdgeSwipe();
    }

    private void settleEdgeSwipe() {
        var under = edgeUnder;
        edgeUnder = null;
        double width = pages.getWidth();
        double progress = shownView.getTranslateX() / width;
        // a finger that stopped before it lifted has no speed left
        boolean held = System.nanoTime() - edgeNanos > EDGE_HOLD_NANOS;
        double velocity = held ? 0 : Math.max(-MAX_EDGE_VELOCITY, Math.min(MAX_EDGE_VELOCITY, edgeVelocity)) / width;
        var outgoing = shownView;
        // where the page would coast to, as UIKit decides it. A page that handles back itself stays.
        if (progress + velocity * EDGE_PROJECTION_SECONDS <= 0.5 || getCurrentPage().onBack()) {
            springPages(Move.BACK, under, outgoing, Motion.EDGE_SWIPE, progress, velocity, false);
            return;
        }
        current.stack.pop();
        leave(getCurrentPage());
        shownView = under;
        outgoing.setMouseTransparent(true);
        springPages(Move.BACK, under, outgoing, Motion.EDGE_SWIPE, progress, velocity, true);
        arrive(current.stack.peek());
    }

    // a navigation while a finger holds the pages, e.g. a removed device that pops everything
    private void cancelEdgeSwipe() {
        edgeStart = null;
        if (edgeUnder != null) {
            edgeUnder = null;
            keepOnly(shownView);
        }
    }

    /* The drawer's swipe from the left edge on a tab's first page, where iOS has no swipe back. The filters
       are on both platforms, but Android's gesture navigation takes the edge first for its back gesture, so
       there it only reaches the app with the navigation buttons. */

    private void drawerEdgePressed(MouseEvent event) {
        drawerStart = null;
        if (drawer == null || event.getButton() != MouseButton.PRIMARY || current.stack.size() > 1 || isSheetShowing()
                || pages.sceneToLocal(event.getSceneX(), event.getSceneY()).getX() > EDGE_WIDTH
                || Drag.isWithin(event.getPickResult().getIntersectedNode())) {
            return;
        }
        drawerStart = new Point2D(event.getSceneX(), event.getSceneY());
        drawerSwiping = false;
    }

    private void drawerEdgeDragged(MouseEvent event) {
        if (drawerStart == null) {
            return;
        }
        if (drawerSwiping) {
            event.consume();
            drawer.dragTo(event.getSceneX());
            return;
        }
        if (drawerStart.distance(event.getSceneX(), event.getSceneY()) <= Gestures.TOUCH_SLOP) {
            return;
        }
        if (event.getSceneX() - drawerStart.getX() <= Math.abs(event.getSceneY() - drawerStart.getY())) {
            drawerStart = null;
            return;
        }
        // not consumed, as for the swipe back
        Event.fireEvent(event.getTarget(), new Event(Gestures.CANCELED));
        drawerSwiping = true;
        drawer.showDragged(this, event.getSceneX());
    }

    private void drawerEdgeReleased(MouseEvent event) {
        if (drawerStart == null || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        drawerStart = null;
        if (drawerSwiping) {
            drawerSwiping = false;
            event.consume();
            drawer.dragReleased();
        }
    }

    // The only place that shows or hides the bars and pads them for the safe area. Inline styles beat
    // the stylesheet, so these repeat the other paddings of the .top-bar, .tab-bar, .bottom-sheet,
    // .action-sheet and .snackbar rules. A hidden bar's edge pads the frame instead. Also shows or
    // hides the FAB or its twin.
    private void applyChrome() {
        var page = getCurrentPage();
        if (page == null) {
            return;
        }
        var bottomBar = page.getBottomBar();
        Region bottom = bottomBar != null ? bottomBar : tabBar;
        if (frame.getBottom() != bottom) {
            frame.setBottom(bottom);
        }
        boolean material = isMaterial();
        // the tabs on Material's navigation rail from the medium width on, iOS keeps the tab bar as UITabBar does
        boolean showRail = material && widthClass.get() != WidthClass.COMPACT;
        if (showRail != railShown) {
            railShown = showRail;
            (showRail ? railItems : tabBar).getChildren().setAll(tabs.stream().map(tab -> (Node) tab.button).toList());
        }
        boolean bottomVisible = chromeVisible && (bottomBar != null || !showRail && !page.isFullScreen());
        setBarVisible(bottom, bottomVisible);
        setBarVisible(rail, chromeVisible && showRail && !page.isFullScreen());
        setBarVisible(page.getTopBar(), chromeVisible);
        // the FAB on top of the rail, as a twin without the label
        boolean fabInRail = showRail && page.getFab() != null && bottomBar == null;
        if (page.getFab() != null) {
            setBarVisible(page.getFab(), chromeVisible && material && !fabInRail);
            setBarVisible(page.getFab().toolbarButton(), !material);
        }
        railFab.getChildren().setAll(fabInRail ? List.of(page.getFab().railButton()) : List.of());
        setBarVisible(railFab, fabInRail);
        if (bottomBar != null) {
            bottomBar.arrange(!material);
        }

        var insets = safeArea.get();
        boolean none = insets == null || insets.equals(Insets.EMPTY);
        frame.setPadding(none ? Insets.EMPTY : new Insets(
                chromeVisible ? 0 : insets.getTop(), insets.getRight(),
                bottomVisible ? 0 : insets.getBottom(), insets.getLeft()));
        tabBar.setStyle(none ? "" : compact.get()
                ? padding(0, 0, Math.max(2, insets.getBottom()), 0)
                : padding(4, 0, Math.max(8, insets.getBottom()), 0));
        if (bottomBar != null) {
            bottomBar.setStyle(none ? "" : padding(0, 0, insets.getBottom(), 0));
        }
        page.getTopBar().setStyle(none ? "" : padding(insets.getTop(), 4, 0, 4));
        rail.setStyle(none ? "" : padding(insets.getTop(), 0, 0, 0));
        if (sheet != null) {
            sheet.getContent().setStyle(none ? "" : padding(8, 0, Math.max(16, insets.getBottom()), 0));
        }
        for (Node child : getChildren()) {
            if (child instanceof Snackbar snackbar) {
                padSnackbar(snackbar);
            } else if (child instanceof SideSheet side) {
                padSideSheet(side);
            }
        }
        applyKeyboard();
    }

    // The panel reaches under the status bar and the bottom edge's bars, its body stays out of them and
    // out of a cutout on the panel's side
    void padSideSheet(SideSheet side) {
        var insets = safeArea.get();
        side.getPanel().setStyle(insets == null || insets.equals(Insets.EMPTY) ? "" : padding(insets.getTop(),
                side.isStart() ? 0 : insets.getRight(), insets.getBottom(), side.isStart() ? insets.getLeft() : 0));
    }

    // Under the status bar on iOS, above the tab bar or the gesture area on Android and above a FAB as
    // Material anchors it, also without a safe area
    void padSnackbar(Snackbar snackbar) {
        var insets = safeArea.get() == null ? Insets.EMPTY : safeArea.get();
        if (isMaterial()) {
            double below = insets.getBottom();
            var bottom = (Region) frame.getBottom();
            if (bottom.isVisible()) {
                // with the padding applyChrome may have set a moment ago
                bottom.applyCss();
                below = bottom.prefHeight(-1);
            }
            var page = getCurrentPage();
            if (page != null && page.getFab() != null && page.getFab().isVisible() && page.getBottomBar() == null) {
                page.getFab().applyCss();
                below += FAB_MARGIN + page.getFab().prefHeight(-1);
            }
            snackbar.setStyle(padding(0, Math.max(16, insets.getRight()), below + 16, Math.max(16, insets.getLeft())));
        } else {
            snackbar.setStyle(padding(Math.max(8, insets.getTop()), Math.max(8, insets.getRight()), 8, Math.max(8, insets.getLeft())));
        }
    }

    // Pads the pages from the bottom up to the keyboard and lifts a sheet a gap above it. The keyboard
    // covers the tab bar, and the sheet's own padding for the home indicator sits behind it.
    private void applyKeyboard() {
        double height = keyboard.get();
        if (height <= 0 && pages.getPadding().getBottom() == 0 && overlay.getPadding().getTop() == 0
                && overlay.getPadding().getBottom() == 0) {
            return;
        }
        // measured without the last lift, a taller keyboard's pushed the tab bar off the screen
        pages.setPadding(Insets.EMPTY);
        layout();
        double belowPages = getHeight() - frame.getLayoutY() - pages.getBoundsInParent().getMaxY();
        pages.setPadding(new Insets(0, 0, Math.max(0, height - belowPages), 0));
        if (sheet != null) {
            // the padding of a sheet that applyChrome styled a moment ago, the skin adds its content to the scene
            sheet.applyCss();
        }
        double sheetPadding = sheet == null ? 0 : ((Region) sheet.getContent()).snappedBottomInset();
        // a sheet squeezed between the keyboard and the status bar scrolls
        double statusBar = height <= 0 || safeArea.get() == null ? 0 : safeArea.get().getTop();
        overlay.setPadding(new Insets(statusBar, 0, height <= 0 ? 0 : Math.max(0, height - sheetPadding + KEYBOARD_GAP), 0));
        layout();
        revealFocusOwner();
    }

    // Scrolls the ScrollPane around the focused text field so the field shows with a gap below it
    private void revealFocusOwner() {
        var focused = getScene() == null ? null : getScene().getFocusOwner();
        if (!(focused instanceof TextInputControl)) {
            return;
        }
        ScrollPane scroll = null;
        for (Node node = focused.getParent(); node != null && node != this; node = node.getParent()) {
            if (node instanceof ScrollPane pane) {
                scroll = pane;
                break;
            }
        }
        if (scroll == null || scroll.getContent() == null) {
            return;
        }
        var content = scroll.getContent();
        double viewport = scroll.getViewportBounds().getHeight();
        double range = content.getLayoutBounds().getHeight() - viewport;
        if (range <= 0) {
            return;
        }
        var field = content.sceneToLocal(focused.localToScene(focused.getLayoutBounds()));
        double top = scroll.getVvalue() * range;
        if (field.getMaxY() + KEYBOARD_GAP > top + viewport) {
            top = field.getMaxY() + KEYBOARD_GAP - viewport;
        } else if (field.getMinY() < top) {
            top = field.getMinY();
        } else {
            return;
        }
        scroll.setVvalue(Math.max(0, Math.min(1, top / range)));
    }

    private static void setBarVisible(Node bar, boolean visible) {
        bar.setVisible(visible);
        bar.setManaged(visible);
    }

    private static String padding(double top, double right, double bottom, double left) {
        return "-fx-padding: " + top + "px " + right + "px " + bottom + "px " + left + "px;";
    }

    private void playPageMotion(Node view, Animation motion) {
        pageMotionEnd = () -> keepOnly(view);
        pageMotion = motion;
        pageMotion.setOnFinished(e -> finishPageMotion());
        pageMotion.play();
    }

    /**
     * Moves the pages from the progress to the end of the move (1), or back to its start (0)
     *
     * @param velocity [progress/s] e.g. from the finger that let go
     */
    private void springPages(Move move, Node incoming, Node outgoing, Spring spring, double progress, double velocity, boolean complete) {
        var motion = new SpringTransition(PAGE_PRECISION, value -> slide(move, incoming, outgoing, value));
        motion.set(progress);
        var kept = complete ? incoming : outgoing;
        pageMotionEnd = () -> keepOnly(kept);
        pageMotion = motion;
        motion.setOnFinished(e -> finishPageMotion());
        motion.animateTo(spring, complete ? 1 : 0, velocity);
        if (motion.getStatus() == Animation.Status.STOPPED) {
            finishPageMotion();
        }
    }

    // 0 shows the outgoing page in place, 1 the incoming one
    private void slide(Move move, Node incoming, Node outgoing, double progress) {
        double width = pages.getWidth();
        double p = Math.max(0, Math.min(1, progress));
        switch (move) {
            case FORWARD -> {
                incoming.setTranslateX(width * (1 - p));
                outgoing.setTranslateX(-width * PARALLAX * p);
                pageDim.setOpacity(p);
            }
            case BACK -> {
                incoming.setTranslateX(-width * PARALLAX * (1 - p));
                outgoing.setTranslateX(width * p);
                pageDim.setOpacity(1 - p);
            }
            case NEXT -> {
                incoming.setTranslateX(width * (1 - p));
                outgoing.setTranslateX(-width * p);
            }
            case PREVIOUS -> {
                incoming.setTranslateX(-width * (1 - p));
                outgoing.setTranslateX(width * p);
            }
            default -> throw new IllegalArgumentException("no slide for " + move);
        }
    }

    private void keepOnly(Node view) {
        // without taking the view out, which would end a press on it
        pages.getChildren().removeIf(child -> child != view);
        view.setTranslateX(0);
        view.setOpacity(1);
        view.setScaleX(1);
        view.setScaleY(1);
        view.setMouseTransparent(false);
    }

    private void finishPageMotion() {
        if (pageMotion != null) {
            var end = pageMotionEnd;
            pageMotion.stop();
            pageMotion = null;
            pageMotionEnd = null;
            end.run();
        }
    }

    private void playSheetMotion(Runnable end, Animation motion) {
        if (!Motion.isOn(this)) {
            end.run();
            return;
        }
        sheetMotionEnd = end;
        sheetMotion = motion;
        sheetMotion.setOnFinished(e -> finishSheetMotion());
        sheetMotion.play();
    }

    /**
     * @param velocity [progress/s]
     */
    private void springSheet(SpringTransition progress, double target, double velocity, Runnable end) {
        if (!Motion.isOn(this)) {
            end.run();
            return;
        }
        sheetMotionEnd = end;
        sheetMotion = progress;
        progress.setOnFinished(e -> finishSheetMotion());
        progress.animateTo(Motion.SHEET, target, velocity);
        if (progress.getStatus() == Animation.Status.STOPPED) {
            finishSheetMotion();
        }
    }

    // 1 shows the sheet, 0 has it just below the screen, and the scrim follows it
    private void placeSheet(Region sheet, Node scrim, double progress) {
        sheet.setTranslateY((1 - progress) * sheetTravel(sheet));
        scrim.setOpacity(Math.max(0, Math.min(1, progress)));
    }

    // the screen's height until the first layout
    private double sheetTravel(Region sheet) {
        return sheet.getHeight() > 0 ? sheet.getHeight() : getHeight();
    }

    private void finishSheetMotion() {
        if (sheetMotion != null) {
            var end = sheetMotionEnd;
            sheetMotion.stop();
            sheetMotion = null;
            sheetMotionEnd = null;
            end.run();
        }
    }

    private void finishKeyboardMotion() {
        if (keyboardMotion != null) {
            keyboardMotion.jumpTo(keyboardMotion.getTotalDuration());
            keyboardMotion.stop();
            keyboardMotion = null;
        }
    }

    private void sheetClosed() {
        var onClose = sheetOnClose;
        sheetOnClose = null;
        if (onClose != null) {
            onClose.run();
        }
    }

    private void removeOverlay() {
        overlay.setVisible(false);
        overlay.setMouseTransparent(false);
        overlay.getChildren().clear();
    }

    private boolean hidePopup() {
        return getScene() != null && hidePopup(getScene().getWindow());
    }

    private boolean isOwnPopup(Window window) {
        return getScene() != null && isOwnPopup(window, getScene().getWindow());
    }

    /**
     * Hides the topmost popup of a stock control over the window as back does, e.g. for an app's back
     * handler without a shell
     *
     * @return false when none was showing
     */
    public static boolean hidePopup(Window window) {
        // as its own Escape would, the onAutoHide is what tells a ComboBox or DatePicker that it closed.
        // Windows lists them in the order they came up, a submenu after its menu.
        var windows = Window.getWindows();
        for (int i = windows.size() - 1; i >= 0; i--) {
            if (windows.get(i) instanceof PopupWindow popup && isOwnPopup(popup, window)) {
                popup.hide();
                if (popup.getOnAutoHide() != null) {
                    popup.getOnAutoHide().handle(new Event(popup, popup, Event.ANY));
                }
                return true;
            }
        }
        return false;
    }

    // one the user dismisses, a menu or a list but not a tooltip, over the window
    private static boolean isOwnPopup(Window window, Window over) {
        if (!(window instanceof PopupWindow popup) || !popup.isShowing() || !popup.isAutoHide() || !popup.isHideOnEscape()
                || over == null) {
            return false;
        }
        Window owner = popup.getOwnerWindow();
        while (owner instanceof PopupWindow parent) {
            owner = parent.getOwnerWindow();
        }
        return owner == over;
    }

    private static class Tab {

        Tab(String name, Icons icon, Page root) {
            this.name = name;
            stack.push(root);
            var pill = new StackPane(icon.create());
            pill.getStyleClass().add("pill");
            var label = new Label(name);
            button = new VBox(pill, label) {
                @Override
                public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                    if (attribute == AccessibleAttribute.SELECTED) {
                        return getPseudoClassStates().contains(SELECTED);
                    }
                    return super.queryAccessibleAttribute(attribute, parameters);
                }

                @Override
                public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                    if (!Gestures.fire(this, action)) {
                        super.executeAccessibleAction(action, parameters);
                    }
                }
            };
            button.getStyleClass().add("tab");
            button.setId("tab-" + name.toLowerCase());
            button.setAccessibleRole(AccessibleRole.TAB_ITEM);
            button.setAccessibleText(name);
        }

        final String name;
        final Deque<Page> stack = new ArrayDeque<>();
        final VBox button;

    }

    private final BorderPane frame = new BorderPane();
    private final StackPane pages = new StackPane();
    private final HBox tabBar = new HBox();
    // takes the tab buttons from the tab bar while it shows
    private final VBox rail = new VBox();
    private final StackPane railFab = new StackPane();
    private final VBox railItems = new VBox();
    private final StackPane overlay = new StackPane();
    // darkens the page under a slide on iOS
    private final Region pageDim = new Region();
    private final List<Tab> tabs = new ArrayList<>();
    private final List<Animation> animations = new ArrayList<>();
    private final ReadOnlyObjectWrapper<Page> currentPage = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyIntegerWrapper navigations = new ReadOnlyIntegerWrapper();
    private final ReadOnlyBooleanWrapper compact = new ReadOnlyBooleanWrapper();
    private final ReadOnlyObjectWrapper<WidthClass> widthClass = new ReadOnlyObjectWrapper<>(WidthClass.COMPACT);
    private final EventHandler<KeyEvent> backKey = this::onKeyReleased;
    private final EventHandler<KeyEvent> popupKey = this::onPopupKey;
    private final ListChangeListener<Window> popups = this::onWindowsChanged;
    private final ObjectProperty<Insets> safeArea = new SimpleObjectProperty<>(Insets.EMPTY);
    private final DoubleProperty keyboard = new SimpleDoubleProperty();
    private Tab current;
    private Node shownView;
    private ScrollPane sheet;
    private Runnable sheetOnClose;
    private boolean sheetMaterial;
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);
    private boolean chromeVisible = true;
    private boolean railShown;
    private NavigationDrawer drawer;
    private Point2D drawerStart;
    private boolean drawerSwiping;
    private Animation pageMotion;
    private Runnable pageMotionEnd;
    private Point2D edgeStart;
    // the page that an edge swipe uncovers, null while there is none
    private VBox edgeUnder;
    private double edgeOrigin;
    private double edgeX;
    private long edgeNanos;
    private double edgeVelocity;
    private Animation sheetMotion;
    private SpringTransition sheetProgress;
    private Runnable sheetMotionEnd;
    private Timeline keyboardMotion;

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass ANDROID = PseudoClass.getPseudoClass("android");
    private static final PseudoClass COMPACT = PseudoClass.getPseudoClass("compact");
    private static final PseudoClass MEDIUM = PseudoClass.getPseudoClass("medium");
    private static final PseudoClass EXPANDED = PseudoClass.getPseudoClass("expanded");
    // below this a phone is in landscape
    private static final double COMPACT_HEIGHT = 520;
    // in scene px, which are points on iOS and dp on Android
    private static final double MEDIUM_WIDTH = 600;
    private static final double EXPANDED_WIDTH = 840;
    private static final double MAX_SHEET_HEIGHT = 0.92;
    private static final double MAX_SHEET_WIDTH = 600;

    // the page underneath moves 30 % of the way on iOS
    private static final double PARALLAX = 0.30;
    private static final double PAGE_PRECISION = 0.001;
    // UIKit's edge swipe starts within about 20 pt of the edge and goes back when the page would coast past half,
    // DrawerLayout's drag starts within 20 dp
    private static final double EDGE_WIDTH = 20;
    private static final double EDGE_PROJECTION_SECONDS = 0.15;
    private static final long EDGE_HOLD_NANOS = 100_000_000;
    // [px/s] a faster flick would only shorten the spring to nothing
    private static final double MAX_EDGE_VELOCITY = 5000;
    // Material's shared axis moves the pages only 30 dp, and fade through grows the new tab from 92 %
    private static final double AXIS_SLIDE = 30;
    private static final double FADE_THROUGH_SCALE = 0.92;
    private static final double SHEET_PRECISION = 0.001;
    // Android's dialog window comes 15 % of the screen up and leaves 12 % down
    private static final double SHEET_OPEN_SLIDE = 0.15;
    private static final double SHEET_CLOSE_SLIDE = 0.12;
    private static final double DISMISS_FRACTION = 0.25;
    private static final double DISMISS_VELOCITY = 1000;
    // between the keyboard and what sits on it, the sheet's buttons or the focused field
    private static final double KEYBOARD_GAP = 16;
    // Material's 16 dp between the FAB and the edges of the content
    private static final double FAB_MARGIN = 16;

    private static final CssMetaData<Shell, Motion.Style> MOTION = Motion.styleMetaData(shell -> shell.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(StackPane.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
