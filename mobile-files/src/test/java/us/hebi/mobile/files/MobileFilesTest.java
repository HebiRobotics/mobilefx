package us.hebi.mobile.files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class MobileFilesTest {

    @Test
    public void desktopSharesNothing(@TempDir Path directory) throws Exception {
        Path file = Files.writeString(directory.resolve("shared.txt"), "text");
        MobileFiles.shareFiles(List.of(file), "subject");
        MobileFiles.shareFiles(List.of(file), null);
        MobileFiles.shareText("https://example.com", "subject");
    }

    @Test
    public void desktopPicksNothing(@TempDir Path directory) {
        CompletableFuture<List<Path>> copies = MobileFiles.pickFiles(directory, List.of("txt"));
        assertTrue(copies.isDone());
        assertEquals(List.of(), copies.join());
    }

    @Test
    public void desktopPicksNoPhotos(@TempDir Path directory) {
        CompletableFuture<List<Path>> copies = MobileFiles.pickPhotos(directory, 5);
        assertTrue(copies.isDone());
        assertEquals(List.of(), copies.join());
    }

    @Test
    public void photosNeedAtLeastOne(@TempDir Path directory) {
        assertThrows(IllegalArgumentException.class, () -> MobileFiles.pickPhotos(directory, 0));
        assertThrows(NullPointerException.class, () -> MobileFiles.pickPhotos(null, 1));
    }

}
