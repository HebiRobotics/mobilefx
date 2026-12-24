package us.hebi.mobile.incubator.audio;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Android's SoundPool and iOS's AVAudioFile only read files. A sound from another source, such as a class path
 * resource, is copied into the cache directory first. MediaSources in mobilefx-host does the same for Media.
 *
 * @author Florian Enner
 * @since 9 Dec 2026
 */
final class SoundClipCache {

    // Returns the path of a file: URL. Other sources are copied once into the cache directory
    static Path toFile(URL source, Path cacheDirectory) throws IOException {
        if (source.getProtocol().equalsIgnoreCase("file")) {
            try {
                return Path.of(source.toURI());
            } catch (URISyntaxException | IllegalArgumentException e) {
                throw new IOException("not a file: " + source, e);
            }
        }
        var connection = source.openConnection();
        try (var in = connection.getInputStream()) {
            long length = connection.getContentLengthLong();
            Path file = cacheDirectory.resolve("mobilefx-sounds").resolve(createCacheName(source.toString(), length, connection.getLastModified()));
            if (length < 0 || !Files.isRegularFile(file) || Files.size(file) != length) {
                Files.createDirectories(file.getParent());
                Path part = file.resolveSibling(file.getFileName() + ".part");
                Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
                Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return file;
        }
    }

    // <hash of the source>-<length>[-<last modified>].<extension>. The decoder needs the extension to detect the format
    static String createCacheName(String source, long length, long lastModified) {
        String name = Integer.toHexString(source.hashCode()) + "-" + length + (lastModified != 0 ? "-" + lastModified : "");
        String path = source.replaceFirst("[?#].*", "");
        String last = path.substring(path.lastIndexOf('/') + 1);
        int dot = last.lastIndexOf('.');
        return dot < 0 || dot == last.length() - 1 ? name : name + last.substring(dot);
    }

    private SoundClipCache() {
    }

}
