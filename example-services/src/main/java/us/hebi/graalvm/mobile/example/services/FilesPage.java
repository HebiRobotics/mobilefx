package us.hebi.graalvm.mobile.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.mobile.files.MobileFiles;
import us.hebi.graalvm.mobile.platform.MobilePlatform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/**
 * mobile-files: shares one or two files of the documents directory or a link, and picks
 * documents into its "picked" directory, any or only .txt ones, and shows the copies with their
 * sizes and the thread the answer came on.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class FilesPage extends VBox {

    FilesPage() {
        super(24);
        Button one = new Button("Share file");
        one.setOnAction(event -> {
            MobileFiles.share(List.of(write("shared.txt")), "A file of the services example");
            say("shared one file");
        });
        Button two = new Button("Share two");
        two.setOnAction(event -> {
            MobileFiles.share(List.of(write("shared.txt"), write("shared.csv")), "");
            say("shared two files");
        });
        Button link = new Button("Share text");
        link.setOnAction(event -> {
            MobileFiles.share("https://www.hebirobotics.com", "A link of the services example");
            say("shared a text");
        });
        Button any = new Button("Pick any");
        any.setOnAction(event -> pick(List.of()));
        Button text = new Button("Pick txt");
        text.setOnAction(event -> pick(List.of("TXT")));

        said.setWrapText(true);
        said.setText(MobileFiles.isAvailable() ? "files available" : "files not available");
        getChildren().addAll(new FlowPane(12, 12, one, two, link, any, text), said);
    }

    private void pick(List<String> extensions) {
        Path directory = MobilePlatform.getDocumentsDirectory().resolve("picked");
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        say("picker asked for " + (extensions.isEmpty() ? "any document" : extensions));
        MobileFiles.pick(directory, extensions).thenAccept(copies -> {
            String thread = Thread.currentThread().getName();
            String text = copies.stream().map(FilesPage::describe).collect(Collectors.joining(", "));
            Platform.runLater(() -> say("picked " + copies.size() + (copies.isEmpty() ? "" : ": " + text) + ", thread " + thread));
        });
    }

    private static String describe(Path file) {
        try {
            return file + " (" + Files.size(file) + " bytes)";
        } catch (IOException e) {
            return file + " (" + e + ")";
        }
    }

    private static Path write(String name) {
        try {
            return Files.writeString(MobilePlatform.getDocumentsDirectory().resolve(name), "written by the services example\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void say(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();

}
