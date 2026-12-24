package us.hebi.mobile.platform.internal;

import jdk.graal.compiler.util.json.JsonPrettyWriter;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Selects the metadata entries of the class path that an image includes. These are the entries without a condition, and
 * those whose condition held after the analysis. Files that no entry lists stay included, and so do all files of a jar
 * without metadata.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
public final class MobileMetadataSelection {

    /** The metadata of a class path entry, null for none, and all files below its META-INF/mobile/ */
    public static final class ClassPathEntry {

        public final MobileMetadata metadata;
        public final Set<String> files;

        public ClassPathEntry(MobileMetadata metadata, Set<String> files) {
            this.metadata = metadata;
            this.files = files;
        }

    }

    /**
     * @param classPath the class path entries by source name, in class path order
     */
    public MobileMetadataSelection(SequencedMap<String, ClassPathEntry> classPath, Predicate<String> classExists, Predicate<String> methodExists,
                                   Predicate<String> isTypeReached, Predicate<String> isMethodReached) {
        List<Object> report = new ArrayList<>();
        classPath.forEach((source, classPathEntry) -> {
            MobileMetadata metadata = classPathEntry.metadata;
            if (metadata == null) {
                return;
            }
            Set<String> excluded = new LinkedHashSet<>();
            Set<String> included = new LinkedHashSet<>();
            List<MobileMetadata.Entry> heldEntries = new ArrayList<>();
            List<Object> entryReports = new ArrayList<>();
            for (MobileMetadata.Entry entry : metadata.entries) {
                for (String path : getPaths(entry)) {
                    if (!classPathEntry.files.contains(path)) {
                        throw new IllegalStateException(metadata.source + ": entry " + entry.name + " names " + path + ", which " + source + " does not contain");
                    }
                }
                if (entry.typeReached != null && !classExists.test(entry.typeReached)) {
                    throw new IllegalStateException(metadata.source + ": entry " + entry.name + " has the unknown class " + entry.typeReached + " in its condition");
                }
                for (String method : entry.methodReached) {
                    if (!methodExists.test(method)) {
                        throw new IllegalStateException(metadata.source + ": entry " + entry.name + " has the unknown method " + method + " in its condition");
                    }
                }
                boolean held = entry.typeReached != null ? isTypeReached.test(entry.typeReached)
                        : entry.methodReached.isEmpty() || entry.methodReached.stream().anyMatch(isMethodReached);
                String condition = entry.typeReached != null ? entry.typeReached : String.join(", ", entry.methodReached);
                String label = source + "'s " + entry.name;
                String reason = condition.isEmpty() ? "no condition" : condition + (held ? " reached" : " not reached");
                (held ? includedEntries : excludedEntries).add(label + " (" + reason + ")");
                if (held) {
                    heldEntries.add(entry);
                    included.addAll(getPaths(entry));
                    androidPermissions.addAll(entry.android.permissions);
                    androidExports.addAll(entry.android.exports);
                    iosExports.addAll(entry.ios.exports);
                    entry.ios.usageDescriptions.forEach((key, text) -> {
                        iosUsageEntries.putIfAbsent(key, label);
                        String previous = iosUsageDescriptions.putIfAbsent(key, text);
                        if (previous != null && !previous.equals(text)) {
                            throw new IllegalStateException(metadata.source + ": entry " + entry.name + " has another text for " + key + " than an entry before it");
                        }
                    });
                } else {
                    excluded.addAll(getPaths(entry));
                }
                entryReports.add(createEntryReport(entry, held));
            }
            excluded.removeAll(included);
            excludedFiles.put(source, Collections.unmodifiableSet(excluded));
            entries.put(source, Collections.unmodifiableList(heldEntries));
            Map<String, Object> sourceReport = new LinkedHashMap<>();
            sourceReport.put("source", source);
            sourceReport.put("mobile", entryReports);
            report.add(sourceReport);
        });
        StringWriter writer = new StringWriter();
        try (JsonPrettyWriter json = new JsonPrettyWriter(writer)) {
            json.print(Map.of("classPath", report));
        } catch (IOException ioe) {
            throw new UncheckedIOException(ioe);
        }
        this.report = writer.toString();
    }

    /**
     * @return the files below META-INF/mobile/ of a class path entry that are only listed by excluded entries
     */
    public Set<String> getExcludedFiles(String source) {
        return excludedFiles.getOrDefault(source, Set.of());
    }

    /** The included entries of a class path entry, in file order */
    public List<MobileMetadata.Entry> getIncludedEntries(String source) {
        return entries.getOrDefault(source, List.of());
    }

    public Set<String> getAndroidPermissions() {
        return Collections.unmodifiableSet(androidPermissions);
    }

    /** C functions that an Android image exports for its host, in class path then file order */
    public Set<String> getAndroidExports() {
        return Collections.unmodifiableSet(androidExports);
    }

    /** C functions that an iOS image exports for its host, in class path then file order */
    public Set<String> getIosExports() {
        return Collections.unmodifiableSet(iosExports);
    }

    public Map<String, String> getIosUsageDescriptions() {
        return Collections.unmodifiableMap(iosUsageDescriptions);
    }

    /** The included entries with the name of the source and the reason, in class path then file order */
    public List<String> describeIncludedEntries() {
        return Collections.unmodifiableList(includedEntries);
    }

    public List<String> describeExcludedEntries() {
        return Collections.unmodifiableList(excludedEntries);
    }

    /** The first included entry that asks for a usage key, by key */
    public Map<String, String> getIosUsageEntries() {
        return Collections.unmodifiableMap(iosUsageEntries);
    }

    /**
     * @return every metadata entry with its condition, whether it held, and what it contributed, in class path then
     * file order
     */
    public String getReport() {
        return report;
    }

    private static List<String> getPaths(MobileMetadata.Entry entry) {
        List<String> paths = new ArrayList<>();
        paths.addAll(entry.android.sources);
        paths.addAll(entry.android.natives);
        if (entry.android.manifest != null) {
            paths.add(entry.android.manifest);
        }
        paths.addAll(entry.ios.natives);
        if (entry.ios.plist != null) {
            paths.add(entry.ios.plist);
        }
        return paths;
    }

    private static Map<String, Object> createEntryReport(MobileMetadata.Entry entry, boolean held) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("name", entry.name);
        report.put("condition", entry.typeReached != null ? Map.of("typeReached", entry.typeReached)
                : entry.methodReached.isEmpty() ? null : Map.of("methodReached", entry.methodReached));
        report.put("held", held);
        report.put("included", held);
        if (held) {
            Map<String, Object> android = new LinkedHashMap<>();
            putIfPresent(android, "permissions", entry.android.permissions);
            putIfPresent(android, "sources", entry.android.sources);
            putIfPresent(android, "natives", entry.android.natives);
            putIfPresent(android, "exports", entry.android.exports);
            putIfPresent(android, "dependencies", entry.android.dependencies);
            putIfPresent(android, "manifest", entry.android.manifest);
            Map<String, Object> ios = new LinkedHashMap<>();
            putIfPresent(ios, "usageDescriptions", entry.ios.usageDescriptions);
            putIfPresent(ios, "natives", entry.ios.natives);
            putIfPresent(ios, "exports", entry.ios.exports);
            putIfPresent(ios, "plist", entry.ios.plist);
            putIfPresent(report, "android", android);
            putIfPresent(report, "ios", ios);
        }
        return report;
    }

    private static void putIfPresent(Map<String, Object> map, String key, Object value) {
        boolean empty = value == null || value instanceof List<?> list && list.isEmpty() || value instanceof Map<?, ?> other && other.isEmpty();
        if (!empty) {
            map.put(key, value);
        }
    }

    private final Map<String, Set<String>> excludedFiles = new HashMap<>();
    private final Map<String, List<MobileMetadata.Entry>> entries = new HashMap<>();
    private final Set<String> androidPermissions = new LinkedHashSet<>();
    private final Set<String> androidExports = new LinkedHashSet<>();
    private final Set<String> iosExports = new LinkedHashSet<>();
    private final Map<String, String> iosUsageDescriptions = new LinkedHashMap<>();
    private final Map<String, String> iosUsageEntries = new LinkedHashMap<>();
    private final List<String> includedEntries = new ArrayList<>();
    private final List<String> excludedEntries = new ArrayList<>();
    private final String report;

}
