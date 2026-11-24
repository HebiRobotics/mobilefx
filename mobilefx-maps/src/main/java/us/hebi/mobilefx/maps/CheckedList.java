package us.hebi.mobilefx.maps;

import javafx.collections.ModifiableObservableListBase;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/**
 * CheckedList refuses an element where it enters, so the app's line throws: a list listener's exception would go to
 * the uncaught handler.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
final class CheckedList<E> extends ModifiableObservableListBase<E> {

    CheckedList(Consumer<? super E> check) {
        this.check = check;
    }

    @Override
    public E get(int index) {
        return list.get(index);
    }

    @Override
    public int size() {
        return list.size();
    }

    // the whole collection first, so a refused element leaves the list as it was
    @Override
    public boolean addAll(Collection<? extends E> elements) {
        elements.forEach(check);
        return super.addAll(elements);
    }

    @Override
    public boolean addAll(int index, Collection<? extends E> elements) {
        elements.forEach(check);
        return super.addAll(index, elements);
    }

    @Override
    public boolean setAll(Collection<? extends E> elements) {
        elements.forEach(check);
        return super.setAll(elements);
    }

    @Override
    protected void doAdd(int index, E element) {
        check.accept(element);
        list.add(index, element);
    }

    @Override
    protected E doSet(int index, E element) {
        check.accept(element);
        return list.set(index, element);
    }

    @Override
    protected E doRemove(int index) {
        return list.remove(index);
    }

    private final Consumer<? super E> check;
    private final List<E> list = new ArrayList<>();

}
