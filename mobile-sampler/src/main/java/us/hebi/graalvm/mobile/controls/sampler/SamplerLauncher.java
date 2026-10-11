package us.hebi.graalvm.mobile.controls.sampler;

import javafx.application.Application;

/**
 * The main class of the jar. JavaFX on the class path refuses to start a main class that is an
 * Application itself ("JavaFX runtime components are missing").
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class SamplerLauncher {

    public static void main(String[] args) {
        Application.launch(Sampler.class, args);
    }

}
