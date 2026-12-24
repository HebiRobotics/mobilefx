package us.hebi.mobile.platform.internal;

import jdk.graal.compiler.util.json.JsonParser;
import jdk.graal.compiler.util.json.JsonParserException;
import org.graalvm.collections.EconomicMap;
import org.graalvm.collections.MapCursor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The entries of one META-INF/mobile/mobile-metadata.json file. Each entry lists what a module adds to the host
 * projects, and the condition under which it does so. Paths are relative to META-INF/mobile/.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
public final class MobileMetadata {

    public static final String FILE = "mobile-metadata.json";

    public static MobileMetadata parse(String source, byte[] json) {
        Object root;
        try {
            root = new JsonParser(new String(json, StandardCharsets.UTF_8)).parse();
        } catch (IOException | JsonParserException e) {
            throw new IllegalStateException(source + " is no valid JSON: " + e.getMessage(), e);
        }
        Reader reader = new Reader(source);
        EconomicMap<String, Object> file = reader.toObject(root, "", Set.of("mobile"));
        List<Entry> entries = new ArrayList<>();
        List<Object> list = reader.toList(file.get("mobile"), "mobile");
        for (int i = 0; i < list.size(); i++) {
            entries.add(reader.readEntry(list.get(i), "mobile[" + i + "]"));
        }
        return new MobileMetadata(source, Collections.unmodifiableList(entries));
    }

    public static final class Entry {

        public final String name;
        /**
         * Condition that holds if a declared method or constructor of this type is reachable, null for none. It is
         * decided at build time. A reachable type is not enough, since GraalVM marks the enclosing class of every
         * reachable nested type as reachable.
         */
        public final String typeReached;
        /**
         * Condition that holds if any overload of one of these methods is reachable, empty for none. The names have the
         * form "fully.qualified.Class#methodName".
         */
        public final List<String> methodReached;
        public final Android android;
        public final Ios ios;

        Entry(String name, String typeReached, List<String> methodReached, Android android, Ios ios) {
            this.name = name;
            this.typeReached = typeReached;
            this.methodReached = methodReached;
            this.android = android;
            this.ios = ios;
        }

    }

    public static final class Android {

        public final List<String> permissions;
        public final List<String> sources;
        public final List<String> natives;
        /** C functions that the host calls */
        public final List<String> exports;
        public final List<String> dependencies;
        public final String manifest;

        Android(List<String> permissions, List<String> sources, List<String> natives, List<String> exports,
                List<String> dependencies, String manifest) {
            this.permissions = permissions;
            this.sources = sources;
            this.natives = natives;
            this.exports = exports;
            this.dependencies = dependencies;
            this.manifest = manifest;
        }

    }

    public static final class Ios {

        public final Map<String, String> usageDescriptions;
        public final List<String> natives;
        /** C functions that the host calls */
        public final List<String> exports;
        public final String plist;

        Ios(Map<String, String> usageDescriptions, List<String> natives, List<String> exports, String plist) {
            this.usageDescriptions = usageDescriptions;
            this.natives = natives;
            this.exports = exports;
            this.plist = plist;
        }

    }

    private MobileMetadata(String source, List<Entry> entries) {
        this.source = source;
        this.entries = entries;
    }

    public final String source;
    public final List<Entry> entries;

    private record Reader(String source) {

        Entry readEntry(Object value, String path) {
            EconomicMap<String, Object> entry = toObject(value, path, Set.of("name", "condition", "android", "ios"));
            String name = readString(entry.get("name"), path + ".name");
            if (name == null) {
                throw createError(path + " has no name");
            }
            String typeReached = null;
            List<String> methodReached = List.of();
            if (entry.containsKey("condition")) {
                String conditionPath = path + ".condition";
                EconomicMap<String, Object> condition = toObject(entry.get("condition"), conditionPath, Set.of("typeReached", "methodReached"));
                if (condition.containsKey("typeReached") == condition.containsKey("methodReached")) {
                    throw createError(conditionPath + " has not exactly one of typeReached and methodReached");
                }
                typeReached = readString(condition.get("typeReached"), conditionPath + ".typeReached");
                methodReached = readStrings(condition.get("methodReached"), conditionPath + ".methodReached");
                if (typeReached == null && methodReached.isEmpty()) {
                    throw createError(conditionPath + (condition.containsKey("typeReached") ? " has no typeReached" : ".methodReached is empty"));
                }
            }
            String androidPath = path + ".android";
            EconomicMap<String, Object> android = toObject(entry.get("android", EconomicMap.create()), androidPath,
                    Set.of("permissions", "sources", "natives", "exports", "dependencies", "manifest"));
            String iosPath = path + ".ios";
            EconomicMap<String, Object> ios = toObject(entry.get("ios", EconomicMap.create()), iosPath, Set.of("usageDescriptions", "natives", "exports", "plist"));
            return new Entry(name, typeReached, methodReached,
                    new Android(readStrings(android.get("permissions"), androidPath + ".permissions"),
                            readStrings(android.get("sources"), androidPath + ".sources"),
                            readStrings(android.get("natives"), androidPath + ".natives"),
                            readStrings(android.get("exports"), androidPath + ".exports"),
                            readStrings(android.get("dependencies"), androidPath + ".dependencies"),
                            readPart(android.get("manifest"), androidPath + ".manifest", "android/manifest.xml")),
                    new Ios(readUsageDescriptions(ios.get("usageDescriptions"), iosPath + ".usageDescriptions"),
                            readStrings(ios.get("natives"), iosPath + ".natives"),
                            readStrings(ios.get("exports"), iosPath + ".exports"),
                            readPart(ios.get("plist"), iosPath + ".plist", "ios/Partial-Info.plist")));
        }

        // The path of a manifest or plist that only belongs to this entry. The file at the path in fixed is read for
        // every jar, so an entry must not list it.
        String readPart(Object value, String path, String fixed) {
            String part = readString(value, path);
            if (fixed.equals(part)) {
                throw createError(path + " is " + fixed + ", which is read for every jar already");
            }
            return part;
        }

        @SuppressWarnings("unchecked")
        EconomicMap<String, Object> toObject(Object value, String path, Set<String> keys) {
            if (!(value instanceof EconomicMap<?, ?>)) {
                throw createError((path.isEmpty() ? "The file" : path) + " is no object");
            }
            EconomicMap<String, Object> object = (EconomicMap<String, Object>) value;
            for (String key : object.getKeys()) {
                if (!keys.contains(key)) {
                    throw createError("unknown key " + (path.isEmpty() ? key : path + "." + key));
                }
            }
            return object;
        }

        @SuppressWarnings("unchecked")
        List<Object> toList(Object value, String path) {
            if (!(value instanceof List<?>)) {
                throw createError(path + " is no list");
            }
            return (List<Object>) value;
        }

        List<String> readStrings(Object value, String path) {
            if (value == null) {
                return List.of();
            }
            List<Object> list = toList(value, path);
            List<String> strings = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                strings.add(readString(list.get(i), path + "[" + i + "]"));
            }
            return Collections.unmodifiableList(strings);
        }

        Map<String, String> readUsageDescriptions(Object value, String path) {
            if (value == null) {
                return Map.of();
            }
            if (!(value instanceof EconomicMap<?, ?> object)) {
                throw createError(path + " is no object");
            }
            Map<String, String> texts = new LinkedHashMap<>();
            MapCursor<?, ?> cursor = object.getEntries();
            while (cursor.advance()) {
                texts.put((String) cursor.getKey(), readString(cursor.getValue(), path + "." + cursor.getKey()));
            }
            return Collections.unmodifiableMap(texts);
        }

        String readString(Object value, String path) {
            if (value != null && !(value instanceof String)) {
                throw createError(path + " is no string");
            }
            return (String) value;
        }

        IllegalStateException createError(String message) {
            return new IllegalStateException(source + ": " + message);
        }

    }

}
