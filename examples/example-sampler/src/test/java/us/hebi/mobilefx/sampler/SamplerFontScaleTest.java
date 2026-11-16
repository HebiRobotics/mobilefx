package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;
import javafx.scene.image.Image;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;

/**
 * Renders every sampler page and demo in the four themes at the system font scales 1.0, 1.3 and 2.0 to
 * target/snapshots-font/&lt;scale&gt;/&lt;theme&gt;/&lt;page&gt;.png with a contact sheet per theme, and lists the text
 * that is truncated, overflows or does not scale in target/snapshots-font/text-fit.md. For looking at, no asserts, so
 * it runs only on request, with -Dmobilefx.fontScaleSnapshots=true; -Dmobilefx.fontScales=0.8235,2.35,3.12 picks other
 * scales beside 1.0, which always runs first, e.g. iOS's xSmall, AX3 and AX5 (Body 14, 40 and 53 pt).
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
@EnabledIfSystemProperty(named = "mobilefx.fontScaleSnapshots", matches = "true")
public class SamplerFontScaleTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.startOrAttach();
        frozen = FxTester.freezeMotion();
        host = FxTester.runAndWait(FakeHost::install);
        snapshots = SnapshotWriter.toDirectory(DIRECTORY);
        snapshots.setScale(1);
    }

    @AfterAll
    public static void reset() throws Exception {
        snapshots.close();
        frozen.close();
        FxTester.runAndWait(() -> {
            host.setFontScale(1);
            host.close();
            MobileTheme.setAppearance(MobileTheme.Appearance.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
        writeReport();
        System.out.println("Font scale snapshots: " + DIRECTORY.toAbsolutePath());
    }

    // one test per theme and scale, each with FxTester's 10 s of its own, and 1.0 first as the base of the theme's others
    @TestFactory
    @ExtendWith(FxTest.OnFxThread.class)
    public List<DynamicTest> snapshotEveryPage() {
        double[] scales = DoubleStream.concat(DoubleStream.of(BASE_SCALE), Arrays.stream(SCALES).filter(scale -> scale != BASE_SCALE)).toArray();
        var tests = new ArrayList<DynamicTest>();
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            for (var scheme : List.of(ColorScheme.LIGHT, ColorScheme.DARK)) {
                for (double scale : scales) {
                    String name = platform.name().toLowerCase(Locale.ROOT) + "-" + scheme.name().toLowerCase(Locale.ROOT) + " at " + scale;
                    tests.add(DynamicTest.dynamicTest(name, () -> snapshotEveryPage(platform, scheme, scale)));
                }
            }
        }
        return tests;
    }

    private static void snapshotEveryPage(MobileOs platform, ColorScheme scheme, double scale) throws Exception {
        FxTester.useTheme(platform, scheme);
        String theme = FxTester.runAndWait(MobileTheme::getName);
        // the font sizes at 1.0 by page and by each node's identity and occurrence, to find those that stay at 2.0
        var baseSizes = BASE_SIZES.computeIfAbsent(theme, key -> new LinkedHashMap<>());
        var baseHits = BASE_HITS.computeIfAbsent(theme, key -> new LinkedHashMap<>());
        String scaleName = String.valueOf(scale);
        FxTester.runAndWait(() -> host.setFontScale(scale));
        snapshots.setDirectory(scaleName + "/" + theme);
        var images = new LinkedHashMap<String, Image>();
        var hits = new LinkedHashMap<String, List<String>>();
        for (var page : SamplerPages.all()) {
            var content = FxTester.runAndWait(page::create);
            var root = show(page, content);
            check(page.getName(), root, scale, baseSizes, baseHits, hits);
            var image = FxTester.runAndWait(() -> SamplerSnapshotTest.withPopups(root, content));
            images.put(page.getName(), image);
            snapshots.write(SamplerSnapshotTest.fileName(page.getName()), image);
            if (page.isDemo()) {
                String name = page.getName() + " - demo";
                var demo = FxTester.runAndWait(() -> page.openDemo(content));
                FxTester.waitForEvents();
                check(name, demo, scale, baseSizes, baseHits, hits);
                var demoImage = FxTester.runAndWait(() -> SamplerSnapshotTest.withPopups(root, demo));
                images.put(name, demoImage);
                snapshots.write(SamplerSnapshotTest.fileName(name), demoImage);
            }
        }
        var sheet = FxTester.runAndWait(() -> SamplerSnapshotTest.contactSheet(scaleName + " " + theme, images));
        snapshots.setDirectory(scaleName);
        snapshots.write(theme, sheet);
        synchronized (REPORT) {
            REPORT.computeIfAbsent(scaleName, key -> new TreeMap<>()).put(theme, hits);
        }
    }

    // the page's content in a MobileRoot frame at the page's width, with its #open control opened
    static VBox show(SamplerPages.SamplerPage page, Region content) throws Exception {
        FxTester.runAndWait(() -> content.setMinHeight(Region.USE_PREF_SIZE));
        var frame = new MobileRoot(new VBox(content));
        VBox.setVgrow(frame, Priority.ALWAYS);
        var root = new VBox(frame);
        root.setPrefWidth(SamplerSnapshotTest.width(page));
        FxTester.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, SamplerSnapshotTest.width(page), SamplerSnapshotTest.STAGE_HEIGHT);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> SamplerSnapshotTest.open(content.lookup("#" + SamplerPages.OPEN)));
        FxTester.waitForEvents();
        return root;
    }

    // at a larger scale only the hits that 1.0 does not have, by node and kind regardless of the numbers
    private static void check(String page, Region from, double scale, Map<String, Map<String, Double>> baseSizes,
                              Map<String, Set<String>> baseHits, Map<String, List<String>> hits) {
        var found = new ArrayList<String>();
        var sizes = new LinkedHashMap<String, Double>();
        FxTester.runAndWait(() -> walk(from, found, sizes));
        if (scale == BASE_SCALE) {
            baseSizes.put(page, sizes);
            baseHits.put(page, found.stream().map(SamplerFontScaleTest::withoutNumbers).collect(Collectors.toSet()));
        } else {
            var base = baseHits.getOrDefault(page, Set.of());
            found.removeIf(hit -> base.contains(withoutNumbers(hit)));
        }
        if (scale == SCALES[SCALES.length - 1]) {
            // by identity, once per page with the number of nodes
            var unscaled = new LinkedHashMap<String, Integer>();
            var base = baseSizes.getOrDefault(page, Map.of());
            sizes.forEach((key, size) -> {
                if (size.equals(base.get(key))) {
                    unscaled.merge(key.substring(0, key.lastIndexOf('#')) + " (" + size + "px)", 1, Integer::sum);
                }
            });
            unscaled.forEach((node, count) -> found.add(NOT_SCALING + node + (count > 1 ? " x" + count : "")));
        }
        hits.put(page, found);
    }

    private static String withoutNumbers(String hit) {
        return hit.replaceAll("\\d+", "N");
    }

    private static void walk(Node node, List<String> hits, Map<String, Double> sizes) {
        if (!node.isVisible() || node instanceof TextInputControl) {
            return;
        }
        if (node instanceof Text text && text.getText() != null && !text.getText().isEmpty()) {
            String identity = identity(text);
            int occurrence = 0;
            while (sizes.containsKey(identity + "#" + occurrence)) {
                occurrence++;
            }
            sizes.put(identity + "#" + occurrence, text.getFont().getSize());
            if (text.getParent() instanceof Region parent) {
                var bounds = text.getBoundsInParent();
                var room = parent.getLayoutBounds();
                if (bounds.getMinX() < room.getMinX() - SLACK || bounds.getMaxX() > room.getMaxX() + SLACK
                        || bounds.getMinY() < room.getMinY() - SLACK || bounds.getMaxY() > room.getMaxY() + SLACK) {
                    hits.add(OVERFLOW + identity + " \"" + text.getText() + "\" " + size(bounds.getWidth(), bounds.getHeight())
                            + " in " + size(room.getWidth(), room.getHeight()));
                }
            }
        }
        boolean truncated = false;
        if (node instanceof Labeled labeled && labeled.getText() != null && !labeled.getText().isEmpty()) {
            for (Node child : labeled.getChildrenUnmodifiable()) {
                if (child instanceof Text shown && !labeled.getText().equals(shown.getText())) {
                    hits.add(TRUNCATED + identity(labeled) + " \"" + labeled.getText() + "\" as \"" + shown.getText() + "\"");
                    truncated = true;
                }
            }
        }
        // the root and a scroll pane's viewport are smaller than their content by design
        if (node instanceof Region region && node.isManaged() && node.getParent() != null && !node.getStyleClass().contains("viewport")) {
            double width = region.getContentBias() == Orientation.HORIZONTAL ? region.getWidth() : -1;
            double min = region.minHeight(width);
            double pref = node instanceof Labeled labeled && labeled.getText() != null && !labeled.getText().isEmpty() && !truncated ? region.prefHeight(width) : 0;
            if (Math.max(min, pref) > region.getHeight() + SLACK) {
                hits.add(OVERFLOW + identity(region) + " " + (min > pref ? "min" : "pref") + " height "
                        + Math.round(Math.max(min, pref)) + " in " + Math.round(region.getHeight()));
            }
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> walk(child, hits, sizes));
        }
    }

    private static String size(double width, double height) {
        return Math.round(width) + "x" + Math.round(height);
    }

    // as SlowPaths': the node's class, style classes and id, after the nearest two ancestors with a style class or an id
    static String identity(Node node) {
        var name = new StringBuilder(node.getClass().getSimpleName());
        node.getStyleClass().forEach(style -> name.append('.').append(style));
        if (node.getId() != null) {
            name.append('#').append(node.getId());
        }
        int ancestors = 0;
        for (Node parent = node.getParent(); parent != null && ancestors < 2; parent = parent.getParent()) {
            if (parent.getId() != null || !parent.getStyleClass().isEmpty()) {
                name.insert(0, (parent.getId() != null ? "#" + parent.getId() : "." + parent.getStyleClass().getFirst()) + " ");
                ancestors++;
            }
        }
        return name.toString();
    }

    private static void writeReport() throws Exception {
        var md = new StringBuilder("# Text fit at system font scales\n\n");
        md.append("Summed over the four themes: truncated / overflow per scale, above 1.0 only those that 1.0 does not have, and the text whose size stays at ")
                .append(SCALES[SCALES.length - 1]).append(" as at ").append(BASE_SCALE).append(".\n\n| Page |");
        REPORT.keySet().forEach(scale -> md.append(' ').append(scale).append(" |"));
        md.append(" not scaling |\n|---|");
        REPORT.keySet().forEach(scale -> md.append("---|"));
        md.append("---|\n");
        var pages = new ArrayList<String>();
        REPORT.values().forEach(themes -> themes.values().forEach(byPage -> byPage.keySet().stream()
                .filter(page -> !pages.contains(page)).forEach(pages::add)));
        for (String page : pages) {
            md.append("| ").append(page).append(" |");
            int unscaled = 0;
            for (var themes : REPORT.values()) {
                int truncated = 0, overflow = 0;
                for (var byPage : themes.values()) {
                    for (String hit : byPage.getOrDefault(page, List.of())) {
                        truncated += hit.startsWith(TRUNCATED) ? 1 : 0;
                        overflow += hit.startsWith(OVERFLOW) ? 1 : 0;
                        unscaled += hit.startsWith(NOT_SCALING) ? 1 : 0;
                    }
                }
                md.append(' ').append(truncated).append(" / ").append(overflow).append(" |");
            }
            md.append(' ').append(unscaled).append(" |\n");
        }
        REPORT.forEach((scale, themes) -> themes.forEach((theme, byPage) -> {
            md.append("\n## ").append(scale).append(' ').append(theme).append('\n');
            byPage.forEach((page, hits) -> {
                if (!hits.isEmpty()) {
                    md.append("\n### ").append(page).append("\n\n");
                    hits.forEach(hit -> md.append("- ").append(hit).append('\n'));
                }
            });
        }));
        Files.writeString(DIRECTORY.resolve("text-fit.md"), md);
    }

    private static FxTester.FrozenMotion frozen;
    private static FakeHost host;
    private static SnapshotWriter snapshots;
    private static final Map<String, Map<String, Map<String, List<String>>>> REPORT = new TreeMap<>();
    private static final Map<String, Map<String, Map<String, Double>>> BASE_SIZES = new HashMap<>();
    private static final Map<String, Map<String, Set<String>>> BASE_HITS = new HashMap<>();
    private static final Path DIRECTORY = Path.of("target", "snapshots-font" + SamplerSnapshotTest.WIDTH_SUFFIX);
    private static final double[] SCALES = Arrays.stream(System.getProperty("mobilefx.fontScales", "1.0,1.3,2.0").split(","))
            .mapToDouble(Double::parseDouble).toArray();
    private static final double BASE_SCALE = 1.0;
    private static final double SLACK = 0.5;
    private static final String TRUNCATED = "truncated | ";
    private static final String OVERFLOW = "overflow | ";
    private static final String NOT_SCALING = "not scaling | ";

}
