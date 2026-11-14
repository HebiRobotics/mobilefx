package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.collections.FXCollections;
import javafx.scene.Scene;
import javafx.scene.control.ListView;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A themed ListView with a visible row count is as tall as its first rows from its first layout
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class ListVisibleRowsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void fixedCellSize() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(8);
            list.setFixedCellSize(44);
            ScrollingListViewSkin.setVisibleRowCount(list, 5);
            layOut(platform, list);
            assertEquals(list.snappedTopInset() + 5 * 44 + list.snappedBottomInset(), list.getHeight(), 0.01, platform.toString());
        }
    }

    // the platform's -fx-cell-size, which the cells only have after the list's CSS pass
    @FxTest
    public void themedRows() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(8);
            ScrollingListViewSkin.setVisibleRowCount(list, 5);
            layOut(platform, list);
            var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
            var fifth = flow.getVisibleCell(4);
            assertTrue(fifth.getHeight() > 0, platform + " a styled row");
            assertEquals(flow.getViewportLength(), fifth.getLayoutY() + fifth.getHeight(), 0.01, platform + " five rows");
            assertEquals(list.snappedTopInset() + flow.getViewportLength() + list.snappedBottomInset(), list.getHeight(), 0.01, platform.toString());
        }
    }

    @FxTest
    public void noCountKeepsTheStockHeight() throws Exception {
        var list = list(8);
        layOut(MobileOs.IOS, list);
        assertEquals(400, list.getHeight(), 0.01);
    }

    private static ListView<String> list(int rows) {
        return new ListView<>(FXCollections.observableArrayList(IntStream.range(0, rows).mapToObj(i -> "Row " + i).toList()));
    }

    // one CSS pass and one layout, as the first pulse
    private static void layOut(MobileOs platform, ListView<?> list) {
        var root = new VBox(list);
        var scene = new Scene(root, 300, 1200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
        root.applyCss();
        root.layout();
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}
