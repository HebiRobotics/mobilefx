package us.hebi.mobilefx.web;

import javafx.collections.ListChangeListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The history follows the platform's snapshots, keeping its entries where the list did not change
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebHistoryTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void createEngine() {
        FxTester.runAndWait(() -> {
            engine = new WebEngine(1000);
            history = engine.getHistory();
        });
    }

    @Test
    public void updateKeepsTheCommonPrefix() {
        FxTester.runAndWait(() -> {
            engine.historyChanged(json(2, "a", "A", "b", null, "c", "C"));
            var a = history.getEntries().get(0);
            var b = history.getEntries().get(1);
            var changes = new ArrayList<String>();
            history.getEntries().addListener((ListChangeListener<WebHistory.Entry>) change -> {
                while (change.next()) {
                    changes.add(change.getFrom() + ":" + change.getRemovedSize() + "-" + change.getAddedSize());
                }
            });
            engine.historyChanged(json(2, "a", "A", "b", "B", "d", "D"));
            assertSame(a, history.getEntries().get(0));
            assertSame(b, history.getEntries().get(1));
            assertEquals("B", b.getTitle(), "title of a kept entry");
            assertEquals("d", history.getEntries().get(2).getUrl());
            assertEquals(1, changes.size(), "one list change");
            assertEquals("[url: a, title: A, date: null]", a.toString());
        });
    }

    @Test
    public void currentIndexIsValidInListeners() {
        FxTester.runAndWait(() -> {
            var checks = new ArrayList<String>();
            history.currentIndexProperty().addListener((obs, old, index) ->
                    checks.add(history.getEntries().get(index.intValue()).getUrl()));
            history.getEntries().addListener((ListChangeListener<WebHistory.Entry>) change ->
                    checks.add(history.getEntries().get(history.getCurrentIndex()).getUrl()));
            engine.historyChanged(json(0, "a", null));
            engine.historyChanged(json(2, "a", null, "b", null, "c", null));
            engine.historyChanged(json(1, "a", null, "d", null));
            engine.historyChanged(json(0, "e", null));
            assertEquals(List.of("a", "a", "c", "b", "d", "a", "e"), checks);
        });
    }

    @Test
    public void lastVisitedDateIsSetOnBecomingCurrent() {
        FxTester.runAndWait(() -> {
            engine.historyChanged(json(0, "a", null));
            var a = history.getEntries().get(0);
            var aDate = a.getLastVisitedDate();
            assertNotNull(aDate);
            engine.historyChanged(json(1, "a", null, "b", null));
            var b = history.getEntries().get(1);
            assertNotNull(b.getLastVisitedDate());
            assertSame(aDate, a.getLastVisitedDate(), "kept when not current");
            var bDate = b.getLastVisitedDate();
            engine.historyChanged(json(1, "a", "A", "b", "B"));
            assertSame(bDate, b.getLastVisitedDate(), "kept when staying current");
            engine.historyChanged(json(0, "a", "A", "b", "B"));
            assertNotSame(aDate, a.getLastVisitedDate(), "set again on going back");
            assertSame(bDate, b.getLastVisitedDate());
        });
    }

    @Test
    public void emptyListIsIndexZero() {
        FxTester.runAndWait(() -> {
            engine.historyChanged("{\"index\":-1,\"entries\":[]}");
            assertEquals(0, history.getCurrentIndex());
            assertTrue(history.getEntries().isEmpty());
        });
    }

    @Test
    public void goChecksTheRange() {
        FxTester.runAndWait(() -> {
            history.go(0);
            var e = assertThrows(IndexOutOfBoundsException.class, () -> history.go(-1));
            assertEquals("the effective index -1 is out of the range [0..-1]", e.getMessage());
            engine.historyChanged(json(1, "a", null, "b", null));
            history.go(-1);
            assertEquals(1, history.getCurrentIndex(), "moves with the platform's next snapshot");
            assertThrows(IndexOutOfBoundsException.class, () -> history.go(1));
            assertThrows(IndexOutOfBoundsException.class, () -> history.go(-2));
            assertThrows(UnsupportedOperationException.class, () -> history.getEntries().clear());
        });
    }

    @Test
    public void closeEmptiesTheList() {
        FxTester.runAndWait(() -> {
            engine.historyChanged(json(1, "a", null, "b", null));
            engine.close();
            assertTrue(history.getEntries().isEmpty());
            assertEquals(0, history.getCurrentIndex());
            assertThrows(IndexOutOfBoundsException.class, () -> history.go(-1));
            engine.historyChanged(json(0, "a", null));
            assertTrue(history.getEntries().isEmpty(), "ignored after close");
        });
    }

    @Test
    public void badJsonIsIgnored() {
        FxTester.runAndWait(() -> {
            engine.historyChanged(json(0, "a", null));
            engine.historyChanged("{\"index\":");
            engine.historyChanged("{\"index\":0,\"entries\":[{\"title\":\"no url\"}]}");
            engine.historyChanged("[]");
            engine.historyChanged(null);
            assertEquals(1, history.getEntries().size());
            assertEquals("a", history.getEntries().get(0).getUrl());
        });
    }

    @AfterEach
    public void closeEngine() {
        FxTester.runAndWait(() -> engine.close());
    }

    // the native's JSON for pairs of url and title
    private static String json(int index, String... urlsAndTitles) {
        var entries = new ArrayList<String>();
        for (int i = 0; i < urlsAndTitles.length; i += 2) {
            String title = urlsAndTitles[i + 1] == null ? "null" : WebJson.quote(urlsAndTitles[i + 1]);
            entries.add("{\"url\":" + WebJson.quote(urlsAndTitles[i]) + ",\"title\":" + title + "}");
        }
        return "{\"index\":" + index + ",\"entries\":[" + String.join(",", entries) + "]}";
    }

    private WebEngine engine;
    private WebHistory history;

}
