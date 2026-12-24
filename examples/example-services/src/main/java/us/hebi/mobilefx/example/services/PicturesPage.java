package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.pictures.MobilePictures;
import us.hebi.mobile.platform.MobilePlatform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Shows the calls of {@code MobilePictures}. It takes a picture with the camera app of the system and stores it in the
 * "pictures" directory inside the documents directory. The label shows the file with the size, and the thread of the
 * callback. Another button removes the pictures again.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class PicturesPage extends VBox {

    PicturesPage() {
        super(24);
        Button take = new Button("Take picture");
        take.setOnAction(event -> takePicture());
        Button remove = new Button("Remove pictures");
        remove.setOnAction(event -> removePictures());

        said.setWrapText(true);
        said.setText(MobilePictures.isAvailable() ? "can take a picture" : "cannot take a picture");
        getChildren().addAll(new FlowPane(12, 12, take, remove), said);
    }

    private void takePicture() {
        Path directory = createPicturesDirectory();
        showResult("camera asked for a picture");
        MobilePictures.requestPermission().thenCompose(status -> MobilePictures.takePicture(directory)).thenAccept(file -> {
            String thread = Thread.currentThread().getName();
            String text;
            try {
                text = file == null ? "picture none" : "picture " + file + ", " + Files.size(file) + " bytes, thread " + thread;
            } catch (IOException e) {
                text = "picture " + file + ", " + e + ", thread " + thread;
            }
            String result = text;
            Platform.runLater(() -> showResult(result));
        });
    }

    private void removePictures() {
        int count = 0;
        try (DirectoryStream<Path> pictures = Files.newDirectoryStream(createPicturesDirectory(), "picture-*.jpg")) {
            for (Path picture : pictures) {
                Files.delete(picture);
                count++;
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        showResult("removed " + count + " pictures");
    }

    private static Path createPicturesDirectory() {
        try {
            return Files.createDirectories(MobilePlatform.getDocumentsDirectory().resolve("pictures"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();

}
