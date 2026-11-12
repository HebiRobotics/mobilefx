package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The prebuilt archives an entry ships for one os
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public class MobileLinkFeatureTest {

    @Test
    public void prebuiltArchivesAreTheLibrariesOfTheOsDirectory(@TempDir Path natives) throws IOException {
        Path ios = Files.createDirectories(natives.resolve("ios"));
        Files.createDirectories(natives.resolve("common"));
        Files.createDirectories(natives.resolve("ios-simulator"));
        Files.write(natives.resolve("common/libcommon.a"), new byte[0]);
        Files.write(ios.resolve("libfoo.a"), new byte[0]);
        Files.write(ios.resolve("libbar.a"), new byte[0]);
        Files.write(ios.resolve("foo.c"), new byte[0]);
        Files.write(ios.resolve("foo.a"), new byte[0]);
        assertEquals(List.of(ios.resolve("libbar.a"), ios.resolve("libfoo.a")), MobileLinkFeature.prebuiltArchives(natives, "ios"));
        assertEquals(List.of(), MobileLinkFeature.prebuiltArchives(natives, "ios-simulator"));
        assertEquals(List.of(), MobileLinkFeature.prebuiltArchives(natives, "android"));
    }

}
