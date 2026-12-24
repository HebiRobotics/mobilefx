package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.dataset.DataSet;
import javafx.application.ColorScheme;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.util.Duration;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Live Charts' IMU mode: its segment only where the phone has a gyroscope, the gyroscope's x, y and z from Start
 * until Stop and at rest otherwise
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class ImuModeTest {

    // IMU charts the gyroscope's x, y and z, its samples once per frame, until Stop
    @FxTest
    public void imuChartsTheGyroscope() throws Exception {
        var page = (ChartsPage) show().getCurrentPage();
        var modes = page.getMode().getSegments();
        assertEquals(List.of("Audio", "RNG", "PID"), modes.stream().map(ToggleButton::getText).toList(), "no gyroscope on the desktop");
        page.addImuMode();
        assertEquals(List.of("Audio", "RNG", "PID", "IMU"), modes.stream().map(ToggleButton::getText).toList());
        page.getMode().setSelectedIndex(3);
        var scene = page.getImuChart().getScene();
        assertNotNull(scene, "the IMU's chart shown");
        var series = page.getImuChart().getRenderers().get(0).getDatasets();
        assertEquals(List.of("X", "Y", "Z"), series.stream().map(DataSet::getName).toList());
        var axes = List.of("x", "y", "z");
        assertEquals(axes, page.getImuChart().getRenderers().get(0).getDatasetNodes().stream()
                .flatMap(node -> node.getStyleClass().stream()).filter(axes::contains).toList(), "red, green and blue in charts.css");
        var content = ((ScrollPane) page.getScroller()).getContent();
        assertEquals(List.of("Gyroscope"), items(content).stream().map(ListItem::getTitle).toList());
        assertEquals("x, y, z at max rate (rad/s)", items(content).get(0).getSubtitle());
        assertFalse(page.getPidSegments().isVisible(), "no tabs");
        assertEquals(1, ((ScrollPane) page.getScroller()).getContent().lookupAll(".list-group").size(), "no controls besides the card");
        FxTestToolkit.waitForIdle(scene);
        FxTestToolkit.advance(Duration.seconds(1));
        assertTrue(FxTestToolkit.isIdle(scene), "nothing redraws before Start");

        page.getRun().fire();
        assertTrue(page.isRunning());
        for (int i = 0; i < 3; i++) {
            page.getImuData().onSample(1_000_000_000L + i * 5_000_000L, 0.1 * i, 1.5, -0.2);
        }
        FxTestToolkit.advance(Duration.millis(50));
        assertEquals(List.of(3, 3, 3), series.stream().map(DataSet::getDataCount).toList());
        assertEquals(0.01, series.get(0).get(DataSet.DIM_X, 2), 1e-9, "[s] since the first sample");
        assertEquals(1.5, series.get(1).get(DataSet.DIM_Y, 2));
        page.getRun().fire();
        assertFalse(page.isRunning());
        assertEquals("Start", page.getRun().getText());
        FxTestToolkit.waitForIdle(scene);
        FxTestToolkit.advance(Duration.seconds(1));
        assertTrue(FxTestToolkit.isIdle(scene), "nothing redraws after Stop");

        page.getRun().fire();
        page.getMode().setSelectedIndex(2);
        assertFalse(page.isRunning(), "a switch pauses");
        assertEquals("Start", page.getRun().getText());
        FxTestToolkit.waitForIdle(scene);
        FxTestToolkit.advance(Duration.seconds(1));
        assertTrue(FxTestToolkit.isIdle(scene));
        page.getMode().setSelectedIndex(3);
        assertFalse(page.isRunning());
    }

    private static List<ListItem> items(Node node) {
        var items = new ArrayList<ListItem>();
        if (node instanceof ListItem item && item.getTitle() != null && !item.getTitle().isEmpty()) {
            items.add(item);
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> items.addAll(items(child)));
        }
        return items;
    }

    @FxTest
    public void snapshotsWhileRunning() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            snapshots.setScale(1);
            snapshots.setDirectory("apps");
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTestToolkit.useTheme(platform, scheme);
                    snapshotImu("imu-" + MobileTheme.getName() + ".png", snapshots);
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // 3 s of a 1 Hz turn about each axis, a third of a period apart, 10 samples a frame
    private static void snapshotImu(String name, SnapshotWriter snapshots) throws Exception {
        var page = (ChartsPage) show().getCurrentPage();
        page.addImuMode();
        page.getMode().setSelectedIndex(3);
        page.getRun().fire();
        for (int i = 0; i < 600; i++) {
            double t = i * 0.005;
            page.getImuData().onSample(i * 5_000_000L, Math.sin(2 * Math.PI * t), Math.sin(2 * Math.PI * (t - 1 / 3.0)),
                    Math.sin(2 * Math.PI * (t - 2 / 3.0)));
            if (i % 10 == 9) {
                FxTestToolkit.advance(Duration.millis(50));
            }
        }
        snapshots.write(name, page.getImuChart().getScene().getRoot());
        page.getRun().fire();
    }

    // on a phone without a safe area
    private static Shell show() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> ChartsPage.create());
        FxTestToolkit.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTestToolkit.waitForEvents();
        return shell;
    }

}
