package us.hebi.mobilefx.media;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/**
 * The sources of Media: a URI the natives open (file, http, https) or one Java copies into the cache directory first,
 * such as a classpath resource (resource: in an image, jar: on the JVM)
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
final class MediaSources {

    // the source as given, IllegalArgumentException unless it is a URI with a scheme
    static String check(String source) {
        if (source == null) {
            throw new IllegalArgumentException("source is null");
        }
        URI uri;
        try {
            uri = new URI(source);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("source is not a URI, a file path needs Path.toUri(): " + source, e);
        }
        if (uri.getScheme() == null) {
            throw new IllegalArgumentException("source has no scheme, a file path needs Path.toUri(): " + source);
        }
        return source;
    }

    // whether the natives open the source themselves
    static boolean isNative(String source) {
        String scheme = URI.create(source).getScheme().toLowerCase(Locale.ROOT);
        return scheme.equals("file") || scheme.equals("http") || scheme.equals("https");
    }

    // <hash of the source>-<length>[-<last modified>].<extension>, the extension lets the players tell the container
    static String cacheName(String source, long length, long lastModified) {
        String name = Integer.toHexString(source.hashCode()) + "-" + length + (lastModified != 0 ? "-" + lastModified : "");
        String path = source.replaceFirst("[?#].*", "");
        String last = path.substring(path.lastIndexOf('/') + 1);
        int dot = last.lastIndexOf('.');
        return dot < 0 || dot == last.length() - 1 ? name : name + last.substring(dot);
    }

    // a url the natives open, copying other sources once into the cache directory (synchronous)
    static String toUrl(String source, Path cacheDirectory) throws IOException {
        if (isNative(source)) {
            return source;
        }
        var connection = URI.create(source).toURL().openConnection();
        try (var in = connection.getInputStream()) {
            long length = connection.getContentLengthLong();
            Path file = cacheDirectory.resolve("mobilefx-media").resolve(cacheName(source, length, connection.getLastModified()));
            if (length < 0 || !Files.isRegularFile(file) || Files.size(file) != length) {
                Files.createDirectories(file.getParent());
                Path part = file.resolveSibling(file.getFileName() + ".part");
                Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
                Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return file.toUri().toString();
        }
    }

}
