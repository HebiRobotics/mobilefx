package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.css.TransitionEvent;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A switch of the appearance or the platform shows all its styles in one frame, also in popups and dialog windows, and
 * the transitions of the states run again right after it
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
@Tag("theme-install")
public class ThemeSwitchTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> MobileTheme.setAnimations(MobileTheme.Animations.FULL));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void appearanceSwitchesInOneFrame() throws Exception {
        for (var platform : PLATFORMS) {
            for (double width : WIDTHS) {
                var scene = show(platform, width);
                MobileTheme.setAppearance(Appearance.DARK);
                assertSwitched(platform + " dark, " + width, scene.getRoot());
                MobileTheme.setAppearance(Appearance.LIGHT);
                assertSwitched(platform + " light, " + width, scene.getRoot());
            }
        }
    }

    @FxTest
    public void platformSwitchesInOneFrame() throws Exception {
        for (double width : WIDTHS) {
            var scene = show(MobileOs.IOS, width);
            MobileTheme.setPlatform(MobileOs.ANDROID);
            assertSwitched("to Android, " + width, scene.getRoot());
            MobileTheme.setPlatform(MobileOs.IOS);
            assertSwitched("to iOS, " + width, scene.getRoot());
        }
    }

    @FxTest
    public void popupsAndDialogWindowsSwitchInOneFrame() throws Exception {
        for (var platform : PLATFORMS) {
            var owner = show(platform, 393).getWindow();
            var popup = new Popup();
            popup.getContent().add(controls());
            var dialog = new Stage();
            dialog.initOwner(owner);
            dialog.setScene(new Scene(controls(), 300, 300));
            try {
                popup.show(owner);
                dialog.show();
                FxTestToolkit.waitForIdle();
                MobileTheme.setAppearance(Appearance.DARK);
                assertSwitched(platform + " showing", popup.getScene().getRoot(), dialog.getScene().getRoot());
                var dark = styles(popup.getScene().getRoot(), dialog.getScene().getRoot());

                // switched while hidden
                popup.hide();
                dialog.hide();
                MobileTheme.setAppearance(Appearance.LIGHT);
                FxTestToolkit.waitForIdle();
                popup.show(owner);
                dialog.show();
                FxTestToolkit.advance(ONE_FRAME);
                assertNotEquals(dark, styles(popup.getScene().getRoot(), dialog.getScene().getRoot()), platform + " light");
                assertShowsLastStyles(platform + " shown again", popup.getScene().getRoot(), dialog.getScene().getRoot());
            } finally {
                popup.hide();
                dialog.hide();
            }
        }
    }

    // the pill of the new tab is still fading in on the rail when the theme switches, and the pill of the old tab is
    // still fading out
    @FxTest
    public void switchEndsRunningTransitions() throws Exception {
        var scene = show(MobileOs.ANDROID, 900);
        shell.select(shell.getTabs().get(1));
        FxTestToolkit.advance(Duration.millis(50));
        MobileTheme.setAppearance(Appearance.DARK);
        FxTestToolkit.advance(ONE_FRAME);
        var pill = (Region) scene.getRoot().lookup(".rail .tab:selected .pill");
        var first = pill.getBackground();
        FxTestToolkit.waitForIdle();
        assertEquals(pill.getBackground(), first);
    }

    @FxTest
    public void statesFadeRightAfterTheSwitch() throws Exception {
        for (var platform : PLATFORMS) {
            var scene = show(platform, 393);
            var toggle = (ToggleButton) scene.getRoot().lookup(".switch");
            var runs = new ArrayList<Node>();
            scene.getRoot().addEventHandler(TransitionEvent.RUN, event -> runs.add((Node) event.getTarget()));
            MobileTheme.setAppearance(Appearance.DARK);
            FxTestToolkit.advance(ONE_FRAME);
            assertEquals(List.of(), runs, platform + " the switch itself");
            toggle.setSelected(true);
            FxTestToolkit.advance(ONE_FRAME);
            assertFalse(runs.isEmpty(), platform + " the switch's track or thumb");
        }
    }

    // the styles of the next frame are those left after every transition
    private static void assertSwitched(String message, Parent... roots) {
        var before = styles(roots);
        FxTestToolkit.advance(ONE_FRAME);
        assertNotEquals(before, styles(roots), message + " switches");
        assertShowsLastStyles(message, roots);
    }

    private static void assertShowsLastStyles(String message, Parent... roots) {
        var first = styles(roots);
        FxTestToolkit.waitForIdle();
        var last = styles(roots);
        var late = new ArrayList<String>();
        last.forEach((node, styles) -> {
            if (!styles.equals(first.get(node))) {
                late.add(node.getClass().getSimpleName() + node.getStyleClass() + " in " + node.getParent().getStyleClass());
            }
        });
        assertEquals(List.of(), late, message);
    }

    private static Map<Node, List<Object>> styles(Parent... roots) {
        var styles = new LinkedHashMap<Node, List<Object>>();
        for (var root : roots) {
            collect(root, styles);
        }
        return styles;
    }

    private static void collect(Node node, Map<Node, List<Object>> styles) {
        var values = new ArrayList<>();
        values.add(node.getOpacity());
        values.add(node.getScaleX());
        values.add(node.getScaleY());
        if (node instanceof Region region) {
            if (region.getBackground() != null) {
                region.getBackground().getFills().forEach(fill -> values.add(fill.getFill()));
            }
            if (region.getBorder() != null) {
                region.getBorder().getStrokes().forEach(stroke -> values.add(stroke.getTopStroke()));
            }
        }
        if (node instanceof Labeled labeled) {
            values.add(labeled.getTextFill());
        }
        styles.put(node, values);
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collect(child, styles));
        }
    }

    private static Scene show(MobileOs platform, double width) throws Exception {
        MobileTheme.setPlatform(platform);
        MobileTheme.setAppearance(Appearance.LIGHT);
        shell = new Shell();
        shell.addTab("First", Icons.CHECK, new Page("First", controls()));
        shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane(new Label("Second"))));
        var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(shell)), width, 700);
        FxTestToolkit.waitForIdle(scene);
        return scene;
    }

    private static VBox controls() {
        var toggle = new ToggleButton();
        toggle.getStyleClass().add("switch");
        var icon = new Button("+");
        icon.getStyleClass().add("icon-button");
        var checked = new CheckBox("Checked");
        checked.setSelected(true);
        // the separators beside the selection only show on Android
        var segments = new SegmentedControl("Day", "Week", "Month");
        segments.setSelectedIndex(1);
        return new VBox(new ListGroup("Group", new ListItem("One"), new ListItem("Two")), new Button("Button"), icon, toggle,
                checked, new TextField("Text"), segments);
    }

    private static Shell shell;

    private static final List<MobileOs> PLATFORMS = List.of(MobileOs.IOS, MobileOs.ANDROID);
    // with a tab bar and with a rail
    private static final double[] WIDTHS = {393, 900};
    private static final Duration ONE_FRAME = Duration.millis(16);

}
