package us.hebi.mobilefx.host;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.internal.AppLanguages;

import java.time.LocalDate;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The launcher's locale on an Austrian phone: JavaFX's stock Cancel in the app's language, English when the app
 * declares none, and dates in the phone's format either way
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class StockTextsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        System.setProperty("glass.platform", "Headless");
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        assertTrue(started.await(10, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    @Test
    public void englishWithoutLanguages() {
        assertEquals("Cancel", cancelOnAustrianPhone(null));
    }

    @Test
    public void germanWhenDeclared() {
        assertEquals("Abbrechen", cancelOnAustrianPhone("en,de"));
    }

    private static String cancelOnAustrianPhone(String languages) {
        var locale = Locale.getDefault();
        var display = Locale.getDefault(Locale.Category.DISPLAY);
        var format = Locale.getDefault(Locale.Category.FORMAT);
        var phoneFormat = Locale.forLanguageTag("de-AT-u-hc-h23");
        try {
            Locale.setDefault(Locale.forLanguageTag("de-AT"));
            Locale.setDefault(Locale.Category.FORMAT, phoneFormat);
            if (languages != null) {
                System.setProperty("mobile.app.languages", languages);
            }
            AppLanguages.setDefaultLocale();
            assertEquals(phoneFormat, Locale.getDefault(Locale.Category.FORMAT));
            var cancel = new CompletableFuture<String>();
            Platform.runLater(() -> {
                try {
                    var pane = new DialogPane();
                    pane.getButtonTypes().add(ButtonType.CANCEL);
                    assertEquals("13.11.2026", new DatePicker().getConverter().toString(LocalDate.of(2026, 11, 13)));
                    cancel.complete(((Button) pane.lookupButton(ButtonType.CANCEL)).getText());
                } catch (Throwable t) {
                    cancel.completeExceptionally(t);
                }
            });
            return cancel.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new AssertionError(e);
        } finally {
            System.clearProperty("mobile.app.languages");
            Locale.setDefault(locale);
            Locale.setDefault(Locale.Category.DISPLAY, display);
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

}
