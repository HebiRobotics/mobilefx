package us.hebi.mobilefx.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Media takes URIs with a scheme, and sources the natives cannot open are copied into the cache once
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MediaTest {

    @Test
    public void sourceIsUriWithScheme() {
        assertEquals("https://example.com/clip.mp4", new Media("https://example.com/clip.mp4").getSource());
        assertThrows(IllegalArgumentException.class, () -> new Media(null));
        var noScheme = assertThrows(IllegalArgumentException.class, () -> new Media("clips/clip.mp4"));
        assertTrue(noScheme.getMessage().contains("Path.toUri()"), noScheme.getMessage());
        var malformed = assertThrows(IllegalArgumentException.class, () -> new Media("C:\\clips\\clip.mp4"));
        assertTrue(malformed.getMessage().contains("Path.toUri()"), malformed.getMessage());
    }

    @Test
    public void metadataUnknownAtFirst() {
        var media = new Media("file:/clip.mp4");
        assertTrue(media.getDuration().isUnknown());
        assertEquals(0, media.getWidth());
        assertEquals(0, media.getHeight());
        assertNull(media.getError());
    }

    @Test
    public void nativesOpenFileAndHttp() {
        assertTrue(MediaSources.isNative("file:/data/clip.mp4"));
        assertTrue(MediaSources.isNative("http://example.com/live.m3u8"));
        assertTrue(MediaSources.isNative("HTTPS://example.com/clip.mp4"));
        assertFalse(MediaSources.isNative("resource:/clips/clip.mp4"));
        assertFalse(MediaSources.isNative("jar:file:/app.jar!/clips/clip.mp4"));
    }

    @Test
    public void cacheNameKeepsTheExtension() {
        String hash = Integer.toHexString("resource:/clips/intro.mp4".hashCode());
        assertEquals(hash + "-1234.mp4", MediaSources.cacheName("resource:/clips/intro.mp4", 1234, 0));
        assertTrue(MediaSources.cacheName("resource:/a.mov?v=2#t", 5, 0).endsWith("-5.mov"));
        assertTrue(MediaSources.cacheName("resource:/clips.d/intro", 5, 0).endsWith("-5"), "no extension");
        assertNotEquals(MediaSources.cacheName("resource:/a/clip.mp4", 5, 0), MediaSources.cacheName("resource:/b/clip.mp4", 5, 0));
        assertEquals(hash + "-1234-1700000000000.mp4", MediaSources.cacheName("resource:/clips/intro.mp4", 1234, 1700000000000L), "an updated jar gets a new copy");
    }

    @Test
    public void classpathSourceIsCopiedOnce(@TempDir Path dir) throws IOException {
        Path jar = dir.resolve("app.jar");
        try (var out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("clips/clip.mp4"));
            out.write(new byte[]{1, 2, 3, 4});
        }
        String source = "jar:" + jar.toUri() + "!/clips/clip.mp4";
        Path cache = dir.resolve("cache");
        // a cached JarFile stays open, which keeps Windows from deleting the temp dir
        boolean caches = URLConnection.getDefaultUseCaches("jar");
        URLConnection.setDefaultUseCaches("jar", false);
        try {
            String url = MediaSources.toUrl(source, cache);
            Path copy = Path.of(URI.create(url));
            assertTrue(url.startsWith("file:") && url.endsWith(".mp4"), url);
            assertArrayEquals(new byte[]{1, 2, 3, 4}, Files.readAllBytes(copy));

            Files.write(copy, new byte[]{9, 9, 9, 9});
            assertEquals(url, MediaSources.toUrl(source, cache));
            assertArrayEquals(new byte[]{9, 9, 9, 9}, Files.readAllBytes(copy), "reused at that length");
            assertEquals("file:/clip.mp4", MediaSources.toUrl("file:/clip.mp4", cache));
        } finally {
            URLConnection.setDefaultUseCaches("jar", caches);
        }
    }

}
