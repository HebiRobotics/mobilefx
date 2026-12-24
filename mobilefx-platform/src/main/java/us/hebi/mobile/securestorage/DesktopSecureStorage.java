package us.hebi.mobile.securestorage;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

/**
 * MobileSecureStorage on the desktop: an unencrypted properties file with the values in Base64. The file is read at the
 * first call and rewritten on every change. Only the owner may read it if the file system has POSIX permissions.
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
final class DesktopSecureStorage {

    DesktopSecureStorage(Path file) {
        this.file = file;
    }

    synchronized byte[] get(String key) {
        byte[] value = getValues().get(key);
        return value == null ? null : value.clone();
    }

    synchronized Set<String> getKeys() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(getValues().keySet()));
    }

    synchronized void put(String key, byte[] value) {
        getValues().put(key, value.clone());
        write();
    }

    synchronized void remove(String key) {
        if (getValues().remove(key) != null) {
            write();
        }
    }

    synchronized void clear() {
        getValues().clear();
        write();
    }

    private Map<String, byte[]> getValues() {
        if (values == null) {
            values = read();
        }
        return values;
    }

    private Map<String, byte[]> read() {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (NoSuchFileException e) {
            return new TreeMap<>();
        } catch (IOException e) {
            throw new UncheckedIOException("could not read " + file, e);
        }
        Map<String, byte[]> result = new TreeMap<>();
        for (String key : properties.stringPropertyNames()) {
            try {
                result.put(key, Base64.getDecoder().decode(properties.getProperty(key)));
            } catch (IllegalArgumentException e) {
                // text from another program, which gets lost at the next write
            }
        }
        return result;
    }

    // A temp file moved over the old one, so a crash leaves one of the two whole
    private void write() {
        Properties properties = new Properties();
        values.forEach((key, value) -> properties.setProperty(key, Base64.getEncoder().encodeToString(value)));
        try {
            Path parent = file.toAbsolutePath().getParent();
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            if (parent.getFileSystem().supportedFileAttributeViews().contains("posix")) {
                Files.createDirectories(parent, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
                // a leftover temp file would keep the permissions it was created with
                Files.deleteIfExists(temp);
                Files.createFile(temp, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            } else {
                Files.createDirectories(parent);
            }
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                properties.store(writer, null);
            }
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("could not write " + file, e);
        }
    }

    private final Path file;
    private Map<String, byte[]> values; // read at the first call

}
