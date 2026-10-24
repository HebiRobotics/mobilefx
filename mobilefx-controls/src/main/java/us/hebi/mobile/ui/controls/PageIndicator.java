package us.hebi.mobile.ui.controls;

import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ObjectPropertyBase;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * PageIndicator as UIPageControl, the dots that Compose apps draw under a HorizontalPager on Android: a dot per page
 * with the current one marked ({@link PageIndicatorSkin}), for a {@link Carousel} through {@link #setCarousel}, a
 * {@link Pager} through {@link #setPager} or for any other pager through its page count and selected index. A tap
 * beside the current dot moves a page to that side, a finger along the dots moves page by page. A screen reader sees
 * an adjustable "Page 2 of 5".
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class PageIndicator extends Control {

    public PageIndicator() {
        getStyleClass().add("page-indicator");
        setAccessibleRole(AccessibleRole.SPINNER);
    }

    public PageIndicator(Carousel carousel) {
        this();
        setCarousel(carousel);
    }

    public PageIndicator(Pager pager) {
        this();
        setPager(pager);
    }

    /**
     * The number of pages, one dot each
     */
    public final IntegerProperty pageCountProperty() {
        return pageCount;
    }

    public final int getPageCount() {
        return pageCount.get();
    }

    public final void setPageCount(int value) {
        pageCount.set(value);
    }

    /**
     * The page on screen from 0, which a tap or a finger along the dots changes
     */
    public final IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    public final int getSelectedIndex() {
        return selectedIndex.get();
    }

    public final void setSelectedIndex(int value) {
        selectedIndex.set(value);
    }

    public void select(int index) {
        setSelectedIndex(index);
    }

    /**
     * The carousel whose pages it shows and moves, null for none: its page count bound to the carousel's and its
     * selected index to the carousel's both ways
     */
    public final ObjectProperty<Carousel> carouselProperty() {
        return carousel;
    }

    public final Carousel getCarousel() {
        return carousel.get();
    }

    public final void setCarousel(Carousel value) {
        carousel.set(value);
    }

    /**
     * The pager whose pages it shows and moves, null for none, bound as {@link #carouselProperty()}
     */
    public final ObjectProperty<Pager> pagerProperty() {
        return pager;
    }

    public final Pager getPager() {
        return pager.get();
    }

    public final void setPager(Pager value) {
        pager.set(value);
    }

    // in place of the one followed before
    private void follow(ReadOnlyIntegerProperty count, IntegerProperty current) {
        unfollow(followed);
        pageCount.bind(count);
        selectedIndex.bindBidirectional(current);
        followed = current;
    }

    private void unfollow(IntegerProperty current) {
        if (current != null && current == followed) {
            pageCount.unbind();
            selectedIndex.unbindBidirectional(current);
            followed = null;
        }
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.VALUE_STRING) {
            return getPageCount() == 0 ? "" : Strings.format("page.position", getSelectedIndex() + 1, getPageCount());
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        switch (action) {
            case INCREMENT -> step(1);
            case DECREMENT -> step(-1);
            default -> super.executeAccessibleAction(action, parameters);
        }
    }

    // a page on, as far as there are pages
    void step(int pages) {
        if (getPageCount() > 0) {
            setSelectedIndex(Math.max(0, Math.min(getPageCount() - 1, getSelectedIndex() + pages)));
        }
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new PageIndicatorSkin(this);
    }

    private final IntegerProperty pageCount = new SimpleIntegerProperty(this, "pageCount");
    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex");
    private final ObjectProperty<Carousel> carousel = new ObjectPropertyBase<>() {
        @Override
        protected void invalidated() {
            if (bound != null) {
                unfollow(bound.selectedIndexProperty());
            }
            bound = get();
            if (bound != null) {
                follow(bound.pageCountProperty(), bound.selectedIndexProperty());
            }
        }

        @Override
        public Object getBean() {
            return PageIndicator.this;
        }

        @Override
        public String getName() {
            return "carousel";
        }

        private Carousel bound;
    };
    private final ObjectProperty<Pager> pager = new ObjectPropertyBase<>() {
        @Override
        protected void invalidated() {
            if (bound != null) {
                unfollow(bound.selectedIndexProperty());
            }
            bound = get();
            if (bound != null) {
                follow(bound.pageCountProperty(), bound.selectedIndexProperty());
            }
        }

        @Override
        public Object getBean() {
            return PageIndicator.this;
        }

        @Override
        public String getName() {
            return "pager";
        }

        private Pager bound;
    };
    // the current page of the carousel or pager, the last one set
    private IntegerProperty followed;

}
