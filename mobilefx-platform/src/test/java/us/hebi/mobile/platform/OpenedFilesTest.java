package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The file open listeners get the files of one share in one call, also those from before the first listener
 *
 * @author Florian Enner
 * @since 03 Dec 2026
 */
public class OpenedFilesTest {

    @Test
    public void oneCallPerShare() {
        List<Path> first = List.of(Path.of("b.txt"), Path.of("a.txt"));
        List<Path> second = List.of(Path.of("c.txt"));
        MobilePlatform.deliverFiles(first);
        MobilePlatform.deliverFiles(second);

        List<List<Path>> calls = new ArrayList<>();
        Consumer<List<Path>> listener = calls::add;
        MobilePlatform.addFileOpenListener(listener, Runnable::run);
        try {
            assertEquals(List.of(first, second), calls, "before the first listener");
            MobilePlatform.deliverFiles(first);
            assertEquals(List.of(first, second, first), calls);
        } finally {
            MobilePlatform.removeFileOpenListener(listener);
        }
    }

}
