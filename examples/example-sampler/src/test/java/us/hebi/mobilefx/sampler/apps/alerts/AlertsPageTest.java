package us.hebi.mobilefx.sampler.apps.alerts;

import javafx.application.ColorScheme;
import javafx.event.ActionEvent;
import javafx.scene.AccessibleAction;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.sampler.apps.alerts.AlertsPage.Filter;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Alerts demo with its filters, the search, Done with an Undo that animates the row back in, and an opened alert
 * that turns read. The test also writes pictures of the list in the four themes to target/snapshots/apps.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class AlertsPageTest {

    // hides the waiting snackbars, since their timers would show them in the theme of a later test class
    @AfterEach
    public void hideWaitingSnackbars() {
        FxTestToolkit.runAndWait(() -> {
            var root = MobileRoot.of(shell);
            root.setContent(null);
            root.lookupAll(".snackbar").forEach(snackbar -> ((Snackbar) snackbar).hide());
        });
    }

    @Test
    public void unreadFiltersTheList() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            assertEquals(8, page.getShown().size());
            page.getFilters().setSelectedIndex(Filter.UNREAD.ordinal());
            assertEquals(List.of("Tready", "Rosie", "Daisy", "Treadward"), robots(page));
            assertTrue(page.getShown().stream().noneMatch(AlertRow::isRead));
            assertNull(page.getEmptyState());
        });
    }

    // the leading action marks an unread row read, and the next swipe marks it unread again
    @Test
    public void theLeadingActionTogglesRead() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            var row = page.getShown().getFirst();
            assertFalse(row.isRead());
            assertEquals("Read", row.getLeadingActions().getFirst().getText());
            row.getLeadingActions().getFirst().getOnAction().run();
            assertTrue(row.isRead());
            assertEquals("Unread", row.getLeadingActions().getFirst().getText());
            row.getLeadingActions().getFirst().getOnAction().run();
            assertFalse(row.isRead());
            assertEquals("Read", row.getLeadingActions().getFirst().getText());
        });
    }

    // a row read under Unread leaves the list, under All it stays
    @Test
    public void aRowReadUnderUnreadLeavesTheList() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            var tready = page.getShown().getFirst();
            tready.getLeadingActions().getFirst().getOnAction().run();
            assertSame(tready, page.getShown().getFirst(), "under All");
            tready.getLeadingActions().getFirst().getOnAction().run();
            page.getFilters().setSelectedIndex(Filter.UNREAD.ordinal());
            page.getShown().getFirst().getLeadingActions().getFirst().getOnAction().run();
            assertEquals(List.of("Rosie", "Daisy", "Treadward"), robots(page));
        });
    }

    // the text of the action only changes once the row has moved all the way back
    @Test
    public void theLeadingActionTurnsOverAtRest() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            var row = page.getShown().getFirst();
            row.getRow().setTranslateX(120);
            row.getLeadingActions().getFirst().getOnAction().run();
            assertTrue(row.isRead(), "read at once");
            assertEquals("Read", row.getLeadingActions().getFirst().getText(), "while the row is out");
            row.getRow().setTranslateX(40);
            assertEquals("Read", row.getLeadingActions().getFirst().getText(), "on its way back");
            row.getRow().setTranslateX(0);
            assertEquals("Unread", row.getLeadingActions().getFirst().getText(), "at rest");
        });
    }

    @Test
    public void searchNarrowsAndAnUnmatchedQueryShowsTheEmptyState() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            page.getSearch().setText("maggie");
            assertEquals(List.of("Maggie", "Maggie"), robots(page));
            page.getSearch().setText("firmware");
            assertEquals(List.of("Rosie", "Treadward"), robots(page));
            page.getSearch().setText("gearbox");
            assertEquals(List.of(), robots(page));
            assertNotNull(page.getEmptyState(), "the empty state in place of the list");
            page.getSearch().setText("");
            assertEquals(8, page.getShown().size());
            assertNull(page.getEmptyState());
        });
    }

    @Test
    public void doneRemovesARowUntilUndo() throws Exception {
        var shell = show();
        var page = page(shell);
        var daisy = FxTestToolkit.runAndWait(() -> {
            var row = page.getShown().get(2);
            row.getActions().getFirst().getOnAction().run();
            assertEquals(7, page.getShown().size());
            assertFalse(page.getShown().contains(row));
            return row;
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var undo = shell.getScene().getRoot().lookup(".snackbar .action");
            assertNotNull(undo, "the snackbar with its undo");
            undo.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(8, page.getShown().size());
            assertSame(daisy, page.getShown().get(2), "back in its place");
        });
    }

    @FxTest
    public void undoBringsTheRowBackWithMotion() throws Exception {
        try {
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                MobileTheme.animationsProperty().set(Animations.FULL);
                var shell = show();
                var page = page(shell);
                var daisy = page.getShown().get(2);
                double height = daisy.getHeight();
                daisy.getActions().getFirst().getOnAction().run();
                FxTestToolkit.waitForIdle(shell.getScene());
                assertFalse(page.getShown().contains(daisy), platform + " done");

                var undo = shell.getScene().getRoot().lookup(".snackbar .action");
                assertNotNull(undo, platform + " the snackbar with its undo");
                undo.executeAccessibleAction(AccessibleAction.FIRE);
                assertSame(daisy, page.getShown().get(2), platform + " back in its place");
                FxTestToolkit.advance(Duration.millis(150));
                assertTrue(daisy.getHeight() > 0 && daisy.getHeight() < height, platform + " opening at " + daisy.getHeight() + " px");
                assertTrue(daisy.getOpacity() < 1, platform + " fading in at " + daisy.getOpacity());
                FxTestToolkit.advance(Duration.millis(300));
                assertEquals(height, daisy.getHeight(), platform + " open");
                assertEquals(1, daisy.getOpacity(), platform + " shown");

                MobileTheme.animationsProperty().set(Animations.OFF);
                daisy.getActions().getFirst().getOnAction().run();
                FxTestToolkit.advance(Duration.millis(16));
                shell.getScene().getRoot().lookup(".snackbar .action").executeAccessibleAction(AccessibleAction.FIRE);
                FxTestToolkit.advance(Duration.millis(16));
                assertEquals(height, daisy.getHeight(), platform + " back at once without animations");
                assertEquals(1, daisy.getOpacity(), platform.name());
            }
        } finally {
            MobileTheme.animationsProperty().set(Animations.OFF);
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @Test
    public void openingAnAlertMarksItRead() throws Exception {
        var shell = show();
        var page = page(shell);
        FxTestToolkit.runAndWait(() -> {
            var tready = page.getShown().getFirst();
            assertFalse(tready.isRead());
            tready.getItem().getOnAction().handle(new ActionEvent());
            assertTrue(tready.isRead());
            assertNotSame(page, shell.getCurrentPage(), "the alert on a page of its own");
            assertEquals("Tready", shell.getCurrentPage().getTopAppBar().getTitle());
            page.getFilters().setSelectedIndex(Filter.UNREAD.ordinal());
            assertEquals(List.of("Rosie", "Daisy", "Treadward"), robots(page));
        });
    }

    @Test
    public void writesTheListInTheFourThemes() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "apps"))) {
            snapshots.setScale(1);
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorScheme.DARK)) {
                    FxTestToolkit.useTheme(platform, scheme);
                    var shell = show();
                    String name = "alerts-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    FxTestToolkit.runAndWait(() -> snapshots.write(name, shell.getScene().getRoot()));
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static Shell show() throws Exception {
        return shell = SamplerTests.show(() -> new Shell(new AlertsPage()), 393, 852);
    }

    private static Shell shell;

    private static AlertsPage page(Shell shell) {
        return FxTestToolkit.runAndWait(() -> (AlertsPage) shell.getCurrentPage());
    }

    private static List<String> robots(AlertsPage page) {
        return page.getShown().stream().map(row -> row.getAlert().robot()).toList();
    }

}
