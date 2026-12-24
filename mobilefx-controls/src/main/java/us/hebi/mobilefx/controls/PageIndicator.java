package us.hebi.mobilefx.controls;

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
 * Shows a dot for each page and marks the current page. It can follow a {@link Carousel} ({@link #setCarousel}), a
 * {@link Pager} ({@link #setPager}), or anything else with pages by setting the page count and the selected index.
 * <p>
 * A tap next to the current dot moves by one page to that side, and a finger that moves along the dots moves page by
 * page. Screen readers see an adjustable value such as "Page 2 of 5".
 * <p>
 * Similar to UIPageControl in UIKit. Compose does not have a component for this, but many apps draw such dots below a
 * HorizontalPager.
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
     * The number of pages. Each page gets a dot, up to a maximum number of dots set by the theme.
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
     * The index of the current page, starting at 0. The value changes with a tap or a finger along the dots.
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


    /**
     * The carousel to control, or null for none. The page count is bound to the page count of the carousel. The
     * selected index is bound bidirectionally to the selected index of the carousel.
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
     * The pager to control, or null for none. The page count is bound to the page count of the pager. The selected
     * index is bound bidirectionally to the selected index of the pager.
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

    // replaces the binding to a previous carousel or pager
    private void bindTo(ReadOnlyIntegerProperty count, IntegerProperty current) {
        unbindFrom(followed);
        pageCount.bind(count);
        selectedIndex.bindBidirectional(current);
        followed = current;
    }

    private void unbindFrom(IntegerProperty current) {
        if (current != null && current == followed) {
            pageCount.unbind();
            selectedIndex.unbindBidirectional(current);
            followed = null;
        }
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.VALUE_STRING) {
            return getPageCount() == 0 ? "" : Messages.format("page.position", getSelectedIndex() + 1, getPageCount());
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

    // moves by a number of pages, but not past the first or the last one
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
                unbindFrom(bound.selectedIndexProperty());
            }
            bound = get();
            if (bound != null) {
                bindTo(bound.pageCountProperty(), bound.selectedIndexProperty());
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
                unbindFrom(bound.selectedIndexProperty());
            }
            bound = get();
            if (bound != null) {
                bindTo(bound.pageCountProperty(), bound.selectedIndexProperty());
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
    // the current page of the carousel or pager, whichever was set last
    private IntegerProperty followed;

}
