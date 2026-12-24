package us.hebi.mobile.settings;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

/**
 * MobileSettings on the desktop: a properties file that is read at the first call and rewritten on every change. The
 * text of a value starts with a letter for the type, e.g., "l:42" for a long.
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
final class DesktopSettings {

    DesktopSettings(Path file) {
        this.file = file;
    }

    synchronized String getString(String key, String defaultValue) {
        return getValues().get(key) instanceof String value ? value : defaultValue;
    }

    synchronized boolean getBoolean(String key, boolean defaultValue) {
        return getValues().get(key) instanceof Boolean value ? value : defaultValue;
    }

    synchronized long getLong(String key, long defaultValue) {
        return getValues().get(key) instanceof Long value ? value : defaultValue;
    }

    synchronized double getDouble(String key, double defaultValue) {
        Object value = getValues().get(key);
        if (value instanceof Double number) {
            return number;
        }
        return MobileSettings.parseDouble(value instanceof String text ? text : null, defaultValue);
    }

    synchronized boolean contains(String key) {
        return getValues().containsKey(key);
    }

    synchronized Set<String> getKeys() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(getValues().keySet()));
    }

    synchronized void put(String key, Object value) {
        getValues().put(key, value);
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

    synchronized void flush() {
        if (values != null) {
            write();
        }
    }

    private Map<String, Object> getValues() {
        if (values == null) {
            values = read();
        }
        return values;
    }

    private Map<String, Object> read() {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (NoSuchFileException e) {
            return new TreeMap<>();
        } catch (IOException e) {
            throw new UncheckedIOException("could not read " + file, e);
        }
        Map<String, Object> result = new TreeMap<>();
        for (String key : properties.stringPropertyNames()) {
            Object value = decode(properties.getProperty(key));
            if (value != null) {
                result.put(key, value);
            }
        }
        return result;
    }

    // A temp file moved over the old one, so a crash leaves one of the two whole
    private void write() {
        Properties properties = new Properties();
        values.forEach((key, value) -> properties.setProperty(key, encode(value)));
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                properties.store(writer, null);
            }
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("could not write " + file, e);
        }
    }

    static String encode(Object value) {
        if (value instanceof String) {
            return "s:" + value;
        } else if (value instanceof Boolean) {
            return "b:" + value;
        } else if (value instanceof Long) {
            return "l:" + value;
        } else {
            return "d:" + value;
        }
    }

    // null for text from another program, which gets lost at the next write
    static Object decode(String text) {
        if (text.length() < 2 || text.charAt(1) != ':') {
            return null;
        }
        String value = text.substring(2);
        try {
            return switch (text.charAt(0)) {
                case 's' -> value;
                case 'b' -> Boolean.parseBoolean(value);
                case 'l' -> Long.parseLong(value);
                case 'd' -> Double.parseDouble(value);
                default -> null;
            };
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private final Path file;
    private Map<String, Object> values; // read at the first call

}
