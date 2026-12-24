package us.hebi.mobilefx.host;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The jar contains the Swift package and the Xcode project of an app. The project filled in for the hello example is
 * the same as its ios/ directory.
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
public class HostProjectTest {

    @Test
    public void theClassPathHasTheSwiftPackage() {
        assertNotNull(HostProjectTest.class.getResource("/META-INF/mobile/ios/packages/MobileFxHost/Package.swift"));
        assertNotNull(HostProjectTest.class.getResource("/META-INF/mobile/ios/packages/MobileFxHost/Sources/MobileFxHost/MobileFxHost.swift"));
    }

    @Test
    public void theJarsIosFilesHaveLineFeeds() throws IOException, URISyntaxException {
        for (String directory : List.of("/META-INF/mobile/ios/project", "/META-INF/mobile/ios/packages/MobileFxHost")) {
            List<Path> files;
            try (Stream<Path> walk = Files.walk(Path.of(HostProjectTest.class.getResource(directory).toURI()))) {
                files = walk.filter(Files::isRegularFile).toList();
            }
            assertFalse(files.isEmpty(), directory);
            for (Path file : files) {
                assertFalse(Files.readString(file).contains("\r"), file::toString);
            }
        }
    }

    @Test
    public void theHelloExamplesProjectIsWhatTheBuildWrites() throws IOException, URISyntaxException {
        Path template = Path.of(HostProjectTest.class.getResource("/META-INF/mobile/ios/project").toURI());
        Path hello = Path.of("").toAbsolutePath().getParent().resolve("examples/example-hellofx/ios");
        List<Path> files;
        try (Stream<Path> walk = Files.walk(template)) {
            files = walk.filter(Files::isRegularFile).toList();
        }
        assertEquals(3, files.size(), files::toString);
        for (Path file : files) {
            String name = template.relativize(file).toString().replace('\\', '/').replaceFirst("^gitignore$", ".gitignore");
            String filled = Files.readString(file)
                    .replace("${mobile.app.name}", "HelloFx")
                    .replace("${mobile.app.id}", "us.hebi.mobilefx.example.hello")
                    .replace("${mobile.app.label}", "HelloFx")
                    .replace("${mobile.app.main}", "us.hebi.mobilefx.example.hello.HelloFx")
                    .replace("${mobile.ios.min}", "15.0")
                    .replace("${mobile.target}", "../target");
            assertEquals(Files.readString(hello.resolve(name)).replace("\r\n", "\n"), filled.replace("\r\n", "\n"), name);
        }
    }

}
