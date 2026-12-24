package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.transform.Transform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import us.hebi.mobilefx.controls.BottomSheet.Detent;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pictures of the sheet cards on an iPhone, to look at and not as a reference. They show a card at medium, half way to
 * large, at large, with a pressed row at the bottom of the card, and as tall as its content. The form and page sheets on
 * an iPad are included as well, and everything is in light and dark. The files are in target/sheet-cards. The test only
 * runs on request, with -Dmobilefx.sheetCards=true.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@EnabledIfSystemProperty(named = "mobilefx.sheetCards", matches = "true")
public class SheetCardsDumpTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void dumpsTheCards() throws Exception {
        Files.createDirectories(DIRECTORY);
        for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
            String suffix = "-" + scheme.name().toLowerCase() + ".png";
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(scheme);
                // a press on the row at the bottom of a card without a footer
                var plain = listSheet(false).setDetents(Detent.MEDIUM, Detent.LARGE);
                plain.show(shell);
                waitForIdleAndLayOut(shell);
                var card = Nodes.getSceneBounds(shell.getScene().getRoot().lookup(".sheet-scroll").lookup(".viewport"));
                for (Node row : plain.lookupAll(".action")) {
                    var rowBounds = Nodes.getSceneBounds(row);
                    if (rowBounds.getMinY() < card.getMaxY() && rowBounds.getMaxY() > card.getMaxY()) {
                        row.pseudoClassStateChanged(Gestures.ACTIVE, true);
                    }
                }
                FxTestToolkit.runLayoutPulse(shell.getScene());
                write(shell, "medium-pressed" + suffix);
                plain.hide();
                waitForIdleAndLayOut(shell);

                var bottomSheet = listSheet(true).setDetents(Detent.MEDIUM, Detent.LARGE);
                bottomSheet.show(shell);
                waitForIdleAndLayOut(shell);
                write(shell, "medium" + suffix);

                var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
                // half way up under a finger
                double rest = scroll.getTranslateY();
                double y = 700;
                fire(scroll, MouseEvent.MOUSE_PRESSED, y);
                // past the touch slop first
                for (double left = rest / 2 + 10; left > 0; left -= 10) {
                    y -= Math.min(10, left);
                    fire(scroll, MouseEvent.MOUSE_DRAGGED, y);
                }
                FxTestToolkit.runLayoutPulse(shell.getScene());
                assertEquals(rest / 2, scroll.getTranslateY(), 0.5, "half way");
                write(shell, "half-way" + suffix);
                fire(scroll, MouseEvent.MOUSE_RELEASED, y);
                bottomSheet.setSelectedDetent(Detent.LARGE);
                waitForIdleAndLayOut(shell);
                write(shell, "large" + suffix);
                bottomSheet.hide();

                shortSheet().show(shell);
                waitForIdleAndLayOut(shell);
                write(shell, "content" + suffix);
            });
        }
    }

    @FxTest
    public void dumpsTheForms() throws Exception {
        Files.createDirectories(DIRECTORY);
        for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
            String suffix = "-" + scheme.name().toLowerCase() + ".png";
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(scheme, 1210, 834);
                shell.safeAreaProperty().set(new Insets(24, 0, 20, 0));
                dump(shell, shortSheet(), "form-content" + suffix);
                dump(shell, listSheet(true).setDetents(Detent.LARGE), "form-large" + suffix);
                dump(shell, listSheet(true).setDetents(Detent.MEDIUM, Detent.LARGE), "form-medium" + suffix);
                var page = listSheet(true).setDetents(Detent.LARGE);
                page.setSizing(BottomSheet.Sizing.PAGE);
                dump(shell, page, "page-large" + suffix);
            });
        }
    }

    private static void dump(Shell shell, BottomSheet sheet, String name) {
        sheet.show(shell);
        waitForIdleAndLayOut(shell);
        write(shell, name);
        sheet.hide();
        waitForIdleAndLayOut(shell);
    }

    private static BottomSheet shortSheet() {
        return new BottomSheet("Short").add(new Label("One line")).setFooter(new Button("Done"));
    }

    private static BottomSheet listSheet(boolean footer) {
        var sheet = new BottomSheet("Settings").addMessage("Rows to fill the card.");
        for (int i = 1; i <= 12; i++) {
            sheet.addAction(Icons.CHECK, "Row " + i, () -> {
            });
        }
        if (!footer) {
            return sheet;
        }
        var done = new Button("Done");
        done.getStyleClass().add(Styles.ACCENT);
        return sheet.setFooter(done);
    }

    // The screen of an iPhone 14 Pro with the safe area for its status bar and home indicator. The page has a color, so
    // the inset of the card is visible.
    private static Shell shell(ColorScheme scheme) {
        return shell(scheme, 393, 852);
    }

    private static Shell shell(ColorScheme scheme, double width, double height) {
        var shell = new Shell();
        var behind = new StackPane();
        behind.setStyle("-fx-background-color: #3a7bd5;");
        shell.addTab("Page", Icons.CHECK, new Page("Page", behind));
        var scene = new Scene(new MobileRoot(shell), width, height);
        scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.IOS, 1));
        scene.getPreferences().setColorScheme(scheme);
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
        FxTestToolkit.runLayoutPulse(scene);
        return shell;
    }

    private static void waitForIdleAndLayOut(Shell shell) {
        FxTestToolkit.waitForIdle();
        FxTestToolkit.runLayoutPulse(shell.getScene());
    }

    private static void write(Shell shell, String name) {
        var params = new SnapshotParameters();
        params.setTransform(Transform.scale(2, 2));
        // the screen, not what lies below it
        params.setViewport(new Rectangle2D(0, 0, 2 * shell.getScene().getWidth(), 2 * shell.getScene().getHeight()));
        var image = shell.getScene().getRoot().snapshot(params, null);
        try (OutputStream out = Files.newOutputStream(DIRECTORY.resolve(name))) {
            PngWriter.write(image, out);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static final Path DIRECTORY = Path.of("target", "sheet-cards");

}
