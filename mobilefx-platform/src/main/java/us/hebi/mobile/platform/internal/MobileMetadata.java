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
 * The entries of one META-INF/mobile/mobile-metadata.json. Each lists what a module adds to the host
 * projects and the condition that gates it. Paths are relative to META-INF/mobile/.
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
        EconomicMap<String, Object> file = reader.object(root, "", Set.of("mobile"));
        List<Entry> entries = new ArrayList<>();
        List<Object> list = reader.list(file.get("mobile"), "mobile");
        for (int i = 0; i < list.size(); i++) {
            entries.add(reader.entry(list.get(i), "mobile[" + i + "]"));
        }
        return new MobileMetadata(source, Collections.unmodifiableList(entries));
    }

    public static final class Entry {

        public final String name;
        /** Decided at build time. Holds when a declared method or constructor of the type is reachable, since GraalVM marks the enclosing class of every reachable nested type reachable. Null for none */
        public final String typeReached;
        /** "fully.qualified.Class#methodName" names. Holds when any overload of one is reachable. Empty for none */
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

        Entry entry(Object value, String path) {
            EconomicMap<String, Object> entry = object(value, path, Set.of("name", "condition", "android", "ios"));
            String name = string(entry.get("name"), path + ".name");
            if (name == null) {
                throw error(path + " has no name");
            }
            String typeReached = null;
            List<String> methodReached = List.of();
            if (entry.containsKey("condition")) {
                String conditionPath = path + ".condition";
                EconomicMap<String, Object> condition = object(entry.get("condition"), conditionPath, Set.of("typeReached", "methodReached"));
                if (condition.containsKey("typeReached") == condition.containsKey("methodReached")) {
                    throw error(conditionPath + " has not exactly one of typeReached and methodReached");
                }
                typeReached = string(condition.get("typeReached"), conditionPath + ".typeReached");
                methodReached = strings(condition.get("methodReached"), conditionPath + ".methodReached");
                if (typeReached == null && methodReached.isEmpty()) {
                    throw error(conditionPath + (condition.containsKey("typeReached") ? " has no typeReached" : ".methodReached is empty"));
                }
            }
            String androidPath = path + ".android";
            EconomicMap<String, Object> android = object(entry.get("android", EconomicMap.create()), androidPath,
                    Set.of("permissions", "sources", "natives", "exports", "dependencies", "manifest"));
            String iosPath = path + ".ios";
            EconomicMap<String, Object> ios = object(entry.get("ios", EconomicMap.create()), iosPath, Set.of("usageDescriptions", "natives", "exports", "plist"));
            return new Entry(name, typeReached, methodReached,
                    new Android(strings(android.get("permissions"), androidPath + ".permissions"),
                            strings(android.get("sources"), androidPath + ".sources"),
                            strings(android.get("natives"), androidPath + ".natives"),
                            strings(android.get("exports"), androidPath + ".exports"),
                            strings(android.get("dependencies"), androidPath + ".dependencies"),
                            part(android.get("manifest"), androidPath + ".manifest", "android/manifest.xml")),
                    new Ios(usageDescriptions(ios.get("usageDescriptions"), iosPath + ".usageDescriptions"),
                            strings(ios.get("natives"), iosPath + ".natives"),
                            strings(ios.get("exports"), iosPath + ".exports"),
                            part(ios.get("plist"), iosPath + ".plist", "ios/Partial-Info.plist")));
        }

        // A manifest part or plist fragment of its own, since the jar's fixed one is read anyway
        String part(Object value, String path, String fixed) {
            String part = string(value, path);
            if (fixed.equals(part)) {
                throw error(path + " is " + fixed + ", which is read for every jar already");
            }
            return part;
        }

        @SuppressWarnings("unchecked")
        EconomicMap<String, Object> object(Object value, String path, Set<String> keys) {
            if (!(value instanceof EconomicMap<?, ?>)) {
                throw error((path.isEmpty() ? "The file" : path) + " is no object");
            }
            EconomicMap<String, Object> object = (EconomicMap<String, Object>) value;
            for (String key : object.getKeys()) {
                if (!keys.contains(key)) {
                    throw error("unknown key " + (path.isEmpty() ? key : path + "." + key));
                }
            }
            return object;
        }

        @SuppressWarnings("unchecked")
        List<Object> list(Object value, String path) {
            if (!(value instanceof List<?>)) {
                throw error(path + " is no list");
            }
            return (List<Object>) value;
        }

        List<String> strings(Object value, String path) {
            if (value == null) {
                return List.of();
            }
            List<Object> list = list(value, path);
            List<String> strings = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                strings.add(string(list.get(i), path + "[" + i + "]"));
            }
            return Collections.unmodifiableList(strings);
        }

        Map<String, String> usageDescriptions(Object value, String path) {
            if (value == null) {
                return Map.of();
            }
            if (!(value instanceof EconomicMap<?, ?> object)) {
                throw error(path + " is no object");
            }
            Map<String, String> texts = new LinkedHashMap<>();
            MapCursor<?, ?> cursor = object.getEntries();
            while (cursor.advance()) {
                texts.put((String) cursor.getKey(), string(cursor.getValue(), path + "." + cursor.getKey()));
            }
            return Collections.unmodifiableMap(texts);
        }

        String string(Object value, String path) {
            if (value != null && !(value instanceof String)) {
                throw error(path + " is no string");
            }
            return (String) value;
        }

        IllegalStateException error(String message) {
            return new IllegalStateException(source + ": " + message);
        }

    }

}
