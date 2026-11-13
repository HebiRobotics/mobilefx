package us.hebi.mobilefx.sampler;

import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.FxPlatform;

import java.time.LocalDate;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's start on a German phone: JavaFX's stock Cancel in English, a date picker's date in the German format
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class SamplerLocaleTest {

    @Test
    public void englishTextsGermanFormats() throws Exception {
        FxPlatform.startOrAttach();
        var locale = Locale.getDefault();
        var display = Locale.getDefault(Locale.Category.DISPLAY);
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.GERMANY);
            Sampler.useEnglishTexts();
            FxPlatform.runAndWait(() -> {
                var pane = new DialogPane();
                pane.getButtonTypes().add(ButtonType.CANCEL);
                assertEquals("Cancel", ((Button) pane.lookupButton(ButtonType.CANCEL)).getText());
                assertEquals("13.11.2026", new DatePicker().getConverter().toString(LocalDate.of(2026, 11, 13)));
            });
        } finally {
            Locale.setDefault(locale);
            Locale.setDefault(Locale.Category.DISPLAY, display);
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

}
