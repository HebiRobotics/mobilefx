package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The prebuilt archives an entry ships for one os, which native sources go into an entry's archive, and what an image exports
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

    @Test
    public void anArchiveHoldsOnlyTheSourcesThatAreNotExcluded() {
        List<String> sources = List.of("native/common/shared.c", "native/android/camera.c", "native/android/media.c");
        assertEquals(sources, MobileLinkFeature.includedSources(sources, Set.of()));
        assertEquals(sources, MobileLinkFeature.includedSources(sources, Set.of("android/java/Camera.java")));
        assertEquals(List.of("native/common/shared.c", "native/android/media.c"),
                MobileLinkFeature.includedSources(sources, Set.of("native/android/camera.c")));
        assertEquals(List.of(), MobileLinkFeature.includedSources(sources, Set.copyOf(sources)));
    }

    @Test
    public void anImageExportsTheJniFunctionsAndTheListedOnes() {
        Set<String> functions = new LinkedHashSet<>(List.of("mobile_platform_thread", "mobile_platform_start"));
        assertEquals("{\n  global:\n    JNI_OnLoad;\n    JNI_OnLoad_*;\n    Java_*;\n    mobile_platform_thread;\n    mobile_platform_start;\n};\n",
                MobileLinkFeature.androidExports(functions));
        assertEquals("_JNI_OnLoad*\n_Java_*\n_mobile_platform_thread\n_mobile_platform_start\n", MobileLinkFeature.iosExports(functions));
        assertEquals("_JNI_OnLoad*\n_Java_*\n", MobileLinkFeature.iosExports(Set.of()));
    }

}
