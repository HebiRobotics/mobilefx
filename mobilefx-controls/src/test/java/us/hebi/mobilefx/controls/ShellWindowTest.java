package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The current page hides when the scene of the shell leaves the window, and shows again when a window takes the scene
 * back. Each happens only once, also with navigation in between. Hiding the stage sends nothing.
 *
 * @author Florian Enner
 * @since 28 Nov 2026
 */
public class ShellWindowTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // e.g. FxTestToolkit.showScene. Without onHide, every page that adds a listener in onShow would stay in memory.
    @FxTest
    public void sceneSwapHidesAndTheReturnShows() throws Exception {
        var calls = new ArrayList<String>();
        var scene = show(calls).getScene();
        var stage = (Stage) scene.getWindow();
        assertEquals(List.of("show Root"), calls);
        calls.clear();
        FxTestToolkit.showScene(() -> new Scene(new StackPane()), 393, 700);
        assertEquals(List.of("hide Root"), calls, "the window let go of the scene");
        calls.clear();
        FxTestToolkit.runAndWait(() -> stage.setScene(scene));
        assertEquals(List.of("show Root"), calls, "the window took it back");
    }

    @FxTest
    public void navigationOffTheWindowShowsWhatIsCurrentOnReturn() throws Exception {
        var calls = new ArrayList<String>();
        var shell = show(calls);
        var scene = shell.getScene();
        var stage = (Stage) scene.getWindow();
        FxTestToolkit.showScene(() -> new Scene(new StackPane()), 393, 700);
        calls.clear();
        FxTestToolkit.runAndWait(() -> {
            shell.push(page("Pushed", calls));
            FxTestToolkit.waitForIdle();
            assertTrue(shell.back());
            FxTestToolkit.waitForIdle();
            shell.push(page("Current", calls));
            FxTestToolkit.waitForIdle();
        });
        assertEquals(List.of("removed Pushed"), calls, "no onShow or onHide off the window");
        calls.clear();
        FxTestToolkit.runAndWait(() -> stage.setScene(scene));
        assertEquals(List.of("show Current"), calls, "the page that is current then");
        calls.clear();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(shell.back());
            FxTestToolkit.waitForIdle();
        });
        assertEquals(List.of("hide Current", "removed Current", "show Root"), calls, "balanced after the return");
    }

    // e.g. a shell in a full screen cover that closes, which has to get onHide before onRemoved
    @FxTest
    public void shellLeavingItsSceneHidesBeforeRemoved() throws Exception {
        var calls = new ArrayList<String>();
        var shell = show(calls);
        calls.clear();
        FxTestToolkit.runAndWait(() -> MobileRoot.of(shell).setContent(null));
        assertEquals(List.of("hide Root", "removed Root"), calls, "once, as on back");
        calls.clear();
        FxTestToolkit.showScene(() -> new Scene(new MobileRoot(shell)), 393, 700);
        assertEquals(List.of("show Root"), calls, "shown again on the new window");
    }

    // a shell that is in its scene before the stage exists, like the first one of an app
    @FxTest
    public void firstWindowSendsNoSecondShow() throws Exception {
        var calls = new ArrayList<String>();
        var shell = FxTestToolkit.runAndWait(() -> shell(calls));
        var scene = FxTestToolkit.runAndWait(() -> new Scene(new MobileRoot(shell)));
        assertEquals(List.of("show Root"), calls, "at arrive, without a window");
        FxTestToolkit.showScene(() -> scene, 393, 700);
        assertEquals(List.of("show Root"), calls, "not again on the first window");
    }

    // as the app going to the background, where the host keeps its scene on the stage
    @FxTest
    public void hidingTheStageSendsNothing() throws Exception {
        var calls = new ArrayList<String>();
        var stage = (Stage) show(calls).getScene().getWindow();
        calls.clear();
        FxTestToolkit.runAndWait(() -> {
            stage.hide();
            stage.show();
        });
        assertEquals(List.of(), calls);
    }

    // A scene that never had a window keeps its styles, so a push styles the page in that scene. This includes nodes
    // that a skin adds, e.g. the outline and the prompt of an outlined field.
    @FxTest
    public void pagePushedInASceneWithoutWindowIsStyledInItsFirstFrame() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            var shell = show(new ArrayList<>(), platform);
            var content = fields();
            var scene = FxTestToolkit.runAndWait(() -> {
                MobileRoot.of(shell).setContent(null);
                var created = scene(shell, platform);
                shell.push(new Page("Pushed", content));
                FxTestToolkit.waitForIdle();
                return created;
            });
            var frames = new ArrayList<List<String>>();
            Runnable pulsed = () -> frames.add(MobileRootTest.describeDrawnFields(content));
            FxTestToolkit.runAndWait(() -> scene.addPostLayoutPulseListener(pulsed));
            FxTestToolkit.showScene(() -> scene, 393, 700);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> scene.removePostLayoutPulseListener(pulsed));
            assertEquals(MobileRootTest.describeDrawnFields(content), frames.getFirst(), platform + " first frame");
        }
    }

    private static Shell show(List<String> calls) throws Exception {
        return show(calls, MobileOs.IOS);
    }

    private static Shell show(List<String> calls, MobileOs platform) throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> shell(calls));
        FxTestToolkit.showScene(() -> scene(shell, platform), 393, 700);
        FxTestToolkit.waitForEvents();
        return shell;
    }

    private static Scene scene(Shell shell, MobileOs platform) {
        var scene = new Scene(new MobileRoot(shell));
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        return scene;
    }

    private static VBox fields() {
        return FxTestToolkit.runAndWait(() -> {
            var labeled = new TextField("Ada Lovelace");
            labeled.setPromptText("Name");
            var prompt = new TextField();
            prompt.setPromptText("Prompt text");
            return new VBox(labeled, prompt, new TextArea("Several lines\nof text"));
        });
    }

    private static Shell shell(List<String> calls) {
        var shell = new Shell();
        shell.addTab("Root", Icons.CHECK, page("Root", calls));
        return shell;
    }

    private static Page page(String title, List<String> calls) {
        return new Page(title, new StackPane()) {
            @Override
            public void onShow() {
                calls.add("show " + title);
            }

            @Override
            public void onHide() {
                calls.add("hide " + title);
            }

            @Override
            public void onRemoved() {
                calls.add("removed " + title);
            }
        };
    }

}
