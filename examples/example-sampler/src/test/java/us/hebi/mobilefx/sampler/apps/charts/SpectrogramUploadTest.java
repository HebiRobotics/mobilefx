package us.hebi.mobilefx.sampler.apps.charts;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import us.hebi.mobilefx.controls.MobileTheme;

import java.lang.management.ManagementFactory;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Logs the cost of the texture uploads of a {@link Spectrogram} in a real window: the CPU time and the allocations per
 * frame on the render thread and on the FX thread. The spectrogram gets a sweep in real time. The test runs alone in a
 * JVM, since it starts the desktop toolkit instead of the headless one.
 */
@EnabledIfSystemProperty(named = "mobilefx.benchmarks", matches = "true")
public class SpectrogramUploadTest {

    @Test
    public void logsUploadCostPerFrame() throws Exception {
        var result = new CompletableFuture<String>();
        Platform.startup(() -> {
            // the theme and the stylesheets of the app, which set the grid and the ticks of the axes
            MobileTheme.install();
            var view = new Spectrogram();
            var chart = view.createChart();
            chart.getStyleClass().add("spectrogram-chart");
            var page = new StackPane(chart);
            page.getStyleClass().add("charts-demo");
            page.getStylesheets().addAll(ChartsPage.CHART_STYLESHEET, ChartsPage.STYLESHEET);
            var stage = new Stage();
            stage.setScene(new Scene(page, 400, 300));
            stage.show();
            view.start(RATE);
            new Meter(view, stage, result).start();
        });
        String line = result.get();
        System.out.println("spectrogram upload: " + line);
        Platform.exit();
    }

    private static class Meter extends AnimationTimer {

        Meter(Spectrogram view, Stage stage, CompletableFuture<String> result) {
            this.view = view;
            this.stage = stage;
            this.result = result;
        }

        @Override
        public void handle(long now) {
            if (start == 0) {
                start = now;
            }
            // as many samples of the sweep as the wall clock says
            long due = (now - start) * RATE / 1_000_000_000L - fed;
            int count = (int) Math.min(due, samples.length);
            for (int i = 0; i < count; i++) {
                samples[i] = SWEEP[(int) ((fed + i) % RATE)];
            }
            fed += due;
            view.append(samples, count);
            view.update();

            long elapsed = now - start;
            if (renderer < 0 && elapsed > WARMUP) {
                renderer = findThread("QuantumRenderer-0");
                frames = 0;
                fxCpu = threads.getCurrentThreadCpuTime();
                fxBytes = threads.getCurrentThreadAllocatedBytes();
                renderCpu = threads.getThreadCpuTime(renderer);
                renderBytes = threads.getThreadAllocatedBytes(renderer);
                // the wall clock, because the animation clock of the tests steps 1/60 s per pulse
                measureStart = System.nanoTime();
            } else if (renderer >= 0 && elapsed > WARMUP + MEASURE) {
                stop();
                double n = frames;
                double seconds = (System.nanoTime() - measureStart) / 1e9;
                result.complete(String.format("%.0fx%.0f px at scale %.2f, hop %d, %.1f fps over %.1f s, render %.1f us %.0f B, fx %.1f us %.0f B per frame, %d columns dropped",
                        view.getImage().getWidth(), view.getImage().getHeight(), stage.getRenderScaleX(),
                        view.getAnalysis().getHop(), n / seconds, seconds,
                        (threads.getThreadCpuTime(renderer) - renderCpu) / n / 1000,
                        (threads.getThreadAllocatedBytes(renderer) - renderBytes) / n,
                        (threads.getCurrentThreadCpuTime() - fxCpu) / n / 1000,
                        (threads.getCurrentThreadAllocatedBytes() - fxBytes) / n,
                        view.getAnalysis().getDroppedSamples() / view.getAnalysis().getHop()));
                view.stop();
            }
            frames++;
        }

        private static long findThread(String name) {
            return Thread.getAllStackTraces().keySet().stream()
                    .filter(thread -> thread.getName().equals(name))
                    .findFirst().orElseThrow().threadId();
        }

        private final Spectrogram view;
        private final Stage stage;
        private final CompletableFuture<String> result;
        private final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        private final float[] samples = new float[RATE / 10];
        private long start;
        private long fed;
        private long renderer = -1;
        private long frames;
        private long measureStart;
        private long fxCpu;
        private long fxBytes;
        private long renderCpu;
        private long renderBytes;

    }

    // a 100 Hz to 10 kHz log sweep, one per second
    private static float[] sweep() {
        float[] sweep = new float[RATE];
        double phase = 0;
        for (int i = 0; i < RATE; i++) {
            phase += 2 * Math.PI * 100 * Math.pow(100, i / (double) RATE) / RATE;
            sweep[i] = (float) (0.1 * Math.sin(phase));
        }
        return sweep;
    }

    private static final int RATE = 48_000;
    private static final float[] SWEEP = sweep();
    private static final long WARMUP = TimeUnit.SECONDS.toNanos(5);
    private static final long MEASURE = TimeUnit.SECONDS.toNanos(10);

}
