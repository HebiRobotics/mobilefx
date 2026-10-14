package us.hebi.graalvm.mobile.controls.sampler;

import javafx.animation.PauseTransition;
import javafx.scene.Parent;
import javafx.scene.control.ChoiceBox;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A start-up check without a touch, once for a file "smoke" in the app's files: opens the page picker,
 * selects the second page, hides the picker and logs "sampler: smoke ok" or what failed. An install
 * script pushes the file and reads the line, so a build whose popups or pages are broken shows in seconds.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class Smoke {

    /**
     * @param area where a page without a shell shows, as the second one
     */
    static void start(Path marker, ChoiceBox<Object> pages, Parent area) {
        if (!Files.exists(marker)) {
            return;
        }
        try {
            Files.delete(marker);
        } catch (IOException e) {
            System.out.println("sampler: smoke cannot delete " + marker + ": " + e);
        }
        after(() -> {
            pages.show();
            after(() -> {
                if (!pages.isShowing() || popups(pages) == 0) {
                    failed("the page picker did not open, popups " + popups(pages));
                    return;
                }
                var second = PagePicker.page(pages, 1);
                pages.getSelectionModel().select(second);
                pages.hide();
                after(() -> {
                    if (pages.isShowing() || popups(pages) != 0) {
                        failed("the page picker did not close, popups " + popups(pages));
                    } else if (pages.getSelectionModel().getSelectedItem() != second || area.lookup(".label") == null) {
                        failed("the second page does not show");
                    } else {
                        System.out.println("sampler: smoke ok");
                    }
                    pages.getSelectionModel().select(PagePicker.page(pages, 0));
                });
            });
        });
    }

    private static void failed(String what) {
        System.out.println("sampler: smoke FAILED: " + what);
    }

    // the picker's menu in the scene under the sampler's root, or a popup's window
    private static long popups(ChoiceBox<?> pages) {
        return pages.getScene().getRoot().lookupAll(".scene-menu").size()
                + Window.getWindows().stream().filter(window -> window instanceof PopupWindow && window.isShowing()).count();
    }

    private static void after(Runnable action) {
        var pause = new PauseTransition(STEP);
        pause.setOnFinished(event -> action.run());
        pause.play();
    }

    // longer than a menu's way in or out on either platform
    private static final Duration STEP = Duration.millis(700);

}
