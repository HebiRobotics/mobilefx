package us.hebi.mobile.ui.sampler;

import javafx.scene.control.ChoiceBox;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The page a measurement starts on, once for a file "page" in the app's files that holds the page's name,
 * so that a script needs no taps on the page picker, whose rows move with every page added.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
class StartPage {

    static void select(Path marker, ChoiceBox<Object> pages) {
        if (!Files.exists(marker)) {
            return;
        }
        try {
            String name = Files.readString(marker).strip();
            Files.delete(marker);
            var page = pages.getItems().stream()
                    .filter(item -> item instanceof SamplerPages.SamplerPage sample && sample.getName().equals(name))
                    .findFirst();
            page.ifPresent(pages.getSelectionModel()::select);
            System.out.println("sampler: start page " + name + (page.isPresent() ? "" : " not found"));
        } catch (IOException e) {
            System.out.println("sampler: start page cannot read " + marker + ": " + e);
        }
    }

}
