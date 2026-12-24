package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The ios/Info.plist of the hello example is the one that the build writes from the modules on the class path
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
public class HelloInfoPlistTest {

    @Test
    public void theHelloExamplesInfoPlistIsWhatTheBuildWrites() throws IOException {
        Map<String, byte[]> fragments = new TreeMap<>();
        for (URL url : Collections.list(getClass().getClassLoader().getResources("META-INF/mobile/ios/Partial-Info.plist"))) {
            try (InputStream in = url.openStream()) {
                fragments.put(url.toString(), in.readAllBytes());
            }
        }
        assertFalse(fragments.isEmpty());
        String written = MobilePackageFeature.createAppInfoPlist(MobilePackageFeature.createInfoPlist("HelloFx", "", fragments));
        Path hello = Path.of("").toAbsolutePath().getParent().resolve("examples/example-hellofx/ios/Info.plist");
        assertEquals(Files.readString(hello).replace("\r\n", "\n"), written.replace("\r\n", "\n"));
    }

}
