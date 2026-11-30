package us.hebi.mobile.pictures;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class MobilePicturesTest {

    @Test
    public void desktopTakesNoPicture(@TempDir Path directory) {
        CompletableFuture<Path> picture = MobilePictures.takePicture(directory);
        assertTrue(picture.isDone());
        assertNull(picture.join());
    }

}
