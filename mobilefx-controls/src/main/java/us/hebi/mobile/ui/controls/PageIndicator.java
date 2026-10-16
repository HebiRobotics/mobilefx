package us.hebi.mobile.ui.controls;

import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ObjectPropertyBase;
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
 * with the current one marked ({@link PageIndicatorSkin}), for a {@link Carousel} through {@link #setCarousel} or for
 * any pager through its page count and current page. A tap beside the current dot moves a page to that side, a finger
 * along the dots moves page by page. A screen reader sees an adjustable "Page 2 of 5".
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class PageIndicator extends Control {

    public PageIndicator() {
        getStyleClass().add("page-indicator");
        setAccessibleRole(AccessibleRole.SPINNER);
    }

    public PageIndicator(Carousel carousel) {
        this();
        setCarousel(carousel);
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
    public final IntegerProperty currentPageProperty() {
        return currentPage;
    }

    public final int getCurrentPage() {
        return currentPage.get();
    }

    public final void setCurrentPage(int value) {
        currentPage.set(value);
    }

    /**
     * The carousel whose pages it shows and moves, null for none: its page count bound to the carousel's and its
     * current page to the carousel's index both ways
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

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.VALUE_STRING) {
            return getPageCount() == 0 ? "" : Strings.format("page.position", getCurrentPage() + 1, getPageCount());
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
            setCurrentPage(Math.max(0, Math.min(getPageCount() - 1, getCurrentPage() + pages)));
        }
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new PageIndicatorSkin(this);
    }

    private final IntegerProperty pageCount = new SimpleIntegerProperty(this, "pageCount");
    private final IntegerProperty currentPage = new SimpleIntegerProperty(this, "currentPage");
    private final ObjectProperty<Carousel> carousel = new ObjectPropertyBase<>() {
        @Override
        protected void invalidated() {
            if (bound != null) {
                pageCount.unbind();
                currentPage.unbindBidirectional(bound.indexProperty());
            }
            bound = get();
            if (bound != null) {
                pageCount.bind(bound.pageCountProperty());
                currentPage.bindBidirectional(bound.indexProperty());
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

}
