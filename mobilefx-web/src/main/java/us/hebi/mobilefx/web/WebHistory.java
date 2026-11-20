package us.hebi.mobilefx.web;

import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * WebHistory: the pages of a WebEngine's session, after JavaFX's WebHistory. Use it from the FX thread only.
 * Departures from JavaFX: there is no maxSize, as the platform keeps what it keeps, the entries are those the
 * platform reports, and lastVisitedDate is when this engine saw the entry become the current one. On the desktop
 * and after the view is closed the list is empty.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebHistory {

    /** One page of the history */
    public final class Entry {

        public String getUrl() {
            return url;
        }

        /** The page's title, null for none */
        public ReadOnlyObjectProperty<String> titleProperty() {
            return title.getReadOnlyProperty();
        }

        public String getTitle() {
            return title.get();
        }

        /** When this engine last saw the entry become the current one, null before that */
        public ReadOnlyObjectProperty<Date> lastVisitedDateProperty() {
            return lastVisitedDate.getReadOnlyProperty();
        }

        public Date getLastVisitedDate() {
            return lastVisitedDate.get();
        }

        @Override
        public String toString() {
            return "[url: " + getUrl()
                    + ", title: " + getTitle()
                    + ", date: " + getLastVisitedDate()
                    + "]";
        }

        private Entry(String url, String title) {
            this.url = url;
            this.title.set(title);
        }

        private final String url;
        private final ReadOnlyObjectWrapper<String> title = new ReadOnlyObjectWrapper<>(this, "title");
        private final ReadOnlyObjectWrapper<Date> lastVisitedDate = new ReadOnlyObjectWrapper<>(this, "lastVisitedDate");

    }

    /** The index of the current page in the entries, 0 for none */
    public ReadOnlyIntegerProperty currentIndexProperty() {
        return currentIndex.getReadOnlyProperty();
    }

    public int getCurrentIndex() {
        return currentIndex.get();
    }

    /** The pages, oldest first */
    public ObservableList<Entry> getEntries() {
        return readOnlyEntries;
    }

    /** Goes back for a negative offset and forward for a positive one, nothing for 0 */
    public void go(int offset) throws IndexOutOfBoundsException {
        WebEngine.checkThread();
        if (offset == 0) {
            return;
        }
        int index = currentIndex.get() + offset;
        if (index < 0 || index >= entries.size()) {
            throw new IndexOutOfBoundsException("the effective index " + index
                    + " is out of the range [0.." + (entries.size() - 1) + "]");
        }
        engine.go(offset);
    }

    WebHistory(WebEngine engine) {
        this.engine = engine;
    }

    // the platform's list, keeping the entries of the common prefix; an index out of range is clamped
    void update(int index, List<String> urls, List<String> titles) {
        int oldIndex = currentIndex.get();
        Entry oldCurrent = oldIndex < entries.size() ? entries.get(oldIndex) : null;
        int common = 0;
        while (common < urls.size() && common < entries.size() && entries.get(common).url.equals(urls.get(common))) {
            entries.get(common).title.set(titles.get(common));
            common++;
        }
        var added = new ArrayList<Entry>();
        for (int i = common; i < urls.size(); i++) {
            added.add(new Entry(urls.get(i), titles.get(i)));
        }
        int newIndex = Math.max(0, Math.min(index, urls.size() - 1));

        // set the index on the side of the list change where it is valid
        boolean indexFirst = newIndex < entries.size();
        if (indexFirst) {
            currentIndex.set(newIndex);
        }
        if (common == entries.size()) {
            entries.addAll(added);
        } else if (added.isEmpty()) {
            entries.remove(common, entries.size());
        } else {
            var all = new ArrayList<>(entries.subList(0, common));
            all.addAll(added);
            entries.setAll(all);
        }
        if (!indexFirst) {
            currentIndex.set(newIndex);
        }

        Entry current = newIndex < entries.size() ? entries.get(newIndex) : null;
        if (current != null && current != oldCurrent) {
            current.lastVisitedDate.set(new Date());
        }
    }

    private final WebEngine engine;
    private final ReadOnlyIntegerWrapper currentIndex = new ReadOnlyIntegerWrapper(this, "currentIndex");
    private final ObservableList<Entry> entries = FXCollections.observableArrayList();
    private final ObservableList<Entry> readOnlyEntries = FXCollections.unmodifiableObservableList(entries);

}
