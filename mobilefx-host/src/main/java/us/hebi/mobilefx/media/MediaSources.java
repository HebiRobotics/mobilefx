package us.hebi.mobilefx.media;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Checks the source of a MediaPlayer and turns it into a URL that the natives can open. The natives open file, http,
 * and https directly. Other sources get copied into the cache directory first, such as a classpath resource (resource:
 * in an image, jar: on the JVM).
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
final class MediaSources {

    // returns the source as given, or throws an IllegalArgumentException if it is not a URI with a scheme
    static String checkSource(String source) {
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

    // Returns an unmodifiable copy in the given order. The players reject some invalid headers and send others as they
    // are. So this throws an IllegalArgumentException for null names or values, for values with a CR, LF, or NUL, and
    // for names that are not RFC 7230 tokens.
    static Map<String, String> checkHeaders(Map<String, String> headers) {
        Objects.requireNonNull(headers, "headers");
        var copy = new LinkedHashMap<String, String>(headers);
        copy.forEach((name, value) -> {
            if (name == null || value == null) {
                throw new IllegalArgumentException("header name or value is null: " + name + ": " + value);
            }
            if (!isToken(name)) {
                throw new IllegalArgumentException("not a header name: " + name);
            }
            if (value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0 || value.indexOf('\0') >= 0) {
                throw new IllegalArgumentException("header value has a CR, LF or NUL: " + name);
            }
        });
        return Collections.unmodifiableMap(copy);
    }

    // the headers as the natives take them, "Name: value" lines joined by \n, empty for none
    static String formatHeaders(Map<String, String> headers) {
        return headers.entrySet().stream()
                .map(header -> header.getKey() + ": " + header.getValue())
                .collect(Collectors.joining("\n"));
    }

    // whether the natives open the source themselves
    static boolean isNative(String source) {
        String scheme = URI.create(source).getScheme().toLowerCase(Locale.ROOT);
        return scheme.equals("file") || scheme.equals("http") || scheme.equals("https");
    }

    // <hash of the source>-<length>[-<last modified>].<extension>. The players use the extension to detect the
    // container.
    static String createCacheName(String source, long length, long lastModified) {
        String name = Integer.toHexString(source.hashCode()) + "-" + length + (lastModified != 0 ? "-" + lastModified : "");
        String path = source.replaceFirst("[?#].*", "");
        String last = path.substring(path.lastIndexOf('/') + 1);
        int dot = last.lastIndexOf('.');
        return dot < 0 || dot == last.length() - 1 ? name : name + last.substring(dot);
    }

    // Returns a URL that the natives can open. Other sources are copied once into the cache directory (synchronous).
    static String toUrl(String source, Path cacheDirectory) throws IOException {
        if (isNative(source)) {
            return source;
        }
        var connection = URI.create(source).toURL().openConnection();
        try (var in = connection.getInputStream()) {
            long length = connection.getContentLengthLong();
            Path file = cacheDirectory.resolve("mobilefx-media").resolve(createCacheName(source, length, connection.getLastModified()));
            if (length < 0 || !Files.isRegularFile(file) || Files.size(file) != length) {
                Files.createDirectories(file.getParent());
                Path part = file.resolveSibling(file.getFileName() + ".part");
                Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
                Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return file.toUri().toString();
        }
    }

    private static boolean isToken(String string) {
        if (string.isEmpty()) {
            return false;
        }
        for (int i = 0; i < string.length(); i++) {
            char c = string.charAt(i);
            boolean alphanumeric = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
            if (!alphanumeric && "!#$%&'*+-.^_`|~".indexOf(c) < 0) {
                return false;
            }
        }
        return true;
    }

}
