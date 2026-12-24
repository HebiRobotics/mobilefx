package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.geometry.Bounds;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Writes one picture per control in iOS and Android light to target/control-pictures/&lt;os&gt;/&lt;control&gt;.png for
 * the controls README. A picture is the part of the sampler page from the caption of the section to the next caption.
 * Runs only with -Dmobilefx.controlPictures=true. A missing page or caption fails the test of that control.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@EnabledIfSystemProperty(named = "mobilefx.controlPictures", matches = "true")
public class SamplerControlPicturesTest {

    private static final List<Picture> PICTURES = List.of(
            picture("Button").on("Buttons"),
            picture("IconButton").on("Buttons"),
            picture("FloatingActionButton").on("Buttons"),
            picture("TextField").on("Text fields"),
            picture("SearchBar").on("Text fields"),
            picture("Switch").on("Selection"),
            picture("SegmentedControl").on("Selection"),
            picture("FilterChip").on("Selection"),
            picture("ComboBox").on("Pickers"),
            picture("WheelPicker").on("Pickers"),
            picture("TimePicker").on("Date and time"),
            picture("DatePicker").on("Date and time"),
            picture("Slider").on("Sliders and joysticks"),
            picture("ProgressBar").on("Progress and empty states"),
            picture("EmptyState").on("Progress and empty states"));

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.ensureStarted();
        frozen = FxTestToolkit.freezeMotion();
        host = FxTestToolkit.runAndWait(FakeHost::install);
        snapshots = SnapshotWriter.toDirectory(DIRECTORY);
        snapshots.setScale(1);
    }

    @AfterAll
    public static void reset() throws Exception {
        snapshots.close();
        frozen.close();
        FxTestToolkit.runAndWait(() -> host.close());
        FxTestToolkit.resetTheme();
        System.out.println("Control pictures: " + DIRECTORY.toAbsolutePath());
    }

    @TestFactory
    @ExtendWith(FxTest.FxThreadExtension.class)
    public List<DynamicTest> pictureEveryControl() {
        var tests = new ArrayList<DynamicTest>();
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            String os = platform.name().toLowerCase(Locale.ROOT);
            for (var picture : PICTURES) {
                tests.add(DynamicTest.dynamicTest(os + " " + picture.control(), () -> write(platform, os, picture)));
            }
        }
        return tests;
    }

    private static void write(MobileOs platform, String os, Picture picture) throws Exception {
        FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
        var page = Samples.getAll().stream().filter(candidate -> candidate.getName().equals(picture.page())).findFirst()
                .orElseThrow(() -> new AssertionError(picture.control() + ": no page \"" + picture.page() + "\""));
        var content = FxTestToolkit.runAndWait(page::createContent);
        var root = SamplerFontScaleTest.show(page, content);
        var caption = FxTestToolkit.runAndWait(() -> find(content, picture.caption()));
        assertNotNull(caption, picture.control() + ": no section \"" + picture.caption() + "\" on " + picture.page());
        var image = FxTestToolkit.runAndWait(() -> crop(root, caption));
        snapshots.setDirectory(os);
        snapshots.write(picture.control(), image);
    }

    // a section caption is a muted label in the column of the page, or a header whose api tag mentions the control
    private static Node find(Node node, String caption) {
        if (node instanceof Label label && isSection(label) && caption.equals(label.getText())) {
            return label;
        }
        var tag = tag(node);
        if (tag != null && List.of(tag.getText().split(" · ")).contains(caption)) {
            return node;
        }
        if (node instanceof Parent parent && tag == null) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                var found = find(child, caption);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean isSection(Node node) {
        return node instanceof Label && node.getStyleClass().contains(Styles.TEXT_MUTED) || tag(node) != null;
    }

    private static Label tag(Node node) {
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (child instanceof Label label && child.getStyleClass().contains("api-tag")) {
                    return label;
                }
            }
        }
        return null;
    }

    // The full width of the column, from the top of the caption to the top of the next caption. The last section goes
    // to the end of the column, because the padding there holds the shadow of the last control.
    private static Image crop(Region root, Node caption) {
        var column = (Parent) caption.getParent();
        var children = column.getChildrenUnmodifiable();
        Bounds columnBounds = root.sceneToLocal(Nodes.getSceneBounds(column));
        double top = root.sceneToLocal(Nodes.getSceneBounds(caption)).getMinY();
        double bottom = columnBounds.getMaxY();
        for (int i = children.indexOf(caption) + 1; i < children.size(); i++) {
            if (isSection(children.get(i))) {
                bottom = root.sceneToLocal(children.get(i).localToScene(children.get(i).getLayoutBounds())).getMinY();
                break;
            }
        }
        var params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        params.setViewport(new Rectangle2D(Math.floor(columnBounds.getMinX()), Math.floor(top),
                Math.ceil(columnBounds.getWidth()), Math.ceil(bottom - top)));
        return root.snapshot(params, null);
    }

    private static Picture picture(String control) {
        return new Picture(control, null, control);
    }

    /** The sampler page and section caption for the picture of a control. The caption defaults to the control name. */
    private record Picture(String control, String page, String caption) {

        Picture on(String page) {
            return new Picture(control, page, caption);
        }

        Picture at(String caption) {
            return new Picture(control, page, caption);
        }

    }

    private static FxTestToolkit.FrozenMotion frozen;
    private static FakeHost host;
    private static SnapshotWriter snapshots;
    private static final Path DIRECTORY = Path.of("target", "control-pictures");

}
