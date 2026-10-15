package us.hebi.graalvm.mobile.controls.sampler;

import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * The sampler's page from fxml-page.fxml, controls of the library next to stock ones and a button whose handler
 * in the controller changes a label. Always there on the JVM, in a phone image only when built with
 * -Dsampler.fxml=true, which also calls MobileFXML.enableReflection(), so the image without it has neither
 * FXMLLoader nor the controls' FXML metadata.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
class FxmlPage {

    static Region create() {
        var loader = new FXMLLoader(FxmlPage.class.getResource("fxml-page.fxml"));
        loader.setController(new Controller());
        try {
            return loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * What an app registers for its own FXML, the library's controls come with MobileFXML.enableReflection()
     */
    @Reachable
    @Reachable(classes = {VBox.class, Label.class, Button.class}, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
    @Reachable(resources = "fxml-page.fxml")
    public static class Controller {

        public void tap() {
            taps++;
            status.setText("Tapped " + taps + (taps == 1 ? " time" : " times"));
        }

        public Label status;
        private int taps;

    }

    // a constant in the phone image, which initializes the class at build time (see the pom)
    static final boolean ON = Boolean.parseBoolean(System.getProperty("mobile.sampler.fxml", "true"));

}
