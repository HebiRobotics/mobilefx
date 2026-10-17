package us.hebi.mobile.platform;

import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.hosted.Feature;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Reads what a jar carries under META-INF/mobile/&lt;os&gt; for the host project and puts it
 * next to the image. On Android that is one library an app depends on as a file, for an image
 * lib&lt;name&gt;.so:
 * <pre>
 * &lt;name&gt;.aar                   jni/arm64-v8a/lib&lt;name&gt;.so, the image
 *                              classes.jar, android/classes of all jars and the
 *                              classes of the .aar files they carry
 *                              AndroidManifest.xml, the permissions of all
 *                              android/permissions.txt and of those .aar files, the
 *                              library name as the application meta-data us.hebi.mobile.library,
 *                              and what all android/manifest.xml have inside their
 *                              &lt;application&gt;: the providers, services and meta-data of a module
 *                              proguard.txt, a keep rule for each of those classes and the rules
 *                              of those .aar files, which R8 applies to the app
 * &lt;name&gt;.aar.libs/             the .aar files that have more than classes and permissions,
 *                              which the app has to depend on itself
 * AndroidManifest.xml.sample    an app manifest to copy once and own from then on
 * repo/                        the same library as a Maven repository. Written when the
 *                              build passes -Dmobile.aar.coordinates=group:artifact:version
 * </pre>
 * On iOS it is mobile/ios/&lt;jar&gt;-Partial-Info.plist for each ios/Partial-Info.plist, in a
 * directory that every build rewrites. The native archives are MobileLinkFeature's.
 * <p>
 * Named in --features, not API.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class MobilePackageFeature implements Feature {

    private static final String MOBILE = "META-INF/mobile/";
    private static final String PRECOMPILED_CLASSES = "android/classes/";
    private static final String MANIFEST_PART = "android/manifest.xml";
    private static final Pattern APPLICATION = Pattern.compile("<application\\b([^>]*)>(.*)</application>", Pattern.DOTALL);
    private static final Pattern ANDROID_NAMESPACE = Pattern.compile("(\\s+xmlns:android=\"[^\"]*\")?\\s*");
    private static final Pattern XML_COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final String FX_ACTIVITY = "us/hebi/mobile/ui/host/android/FxActivity";
    private static final String REQUEST_ACTIVITY = "us.hebi.mobile.platform.android.RequestActivity";
    private static final Pattern USES_PERMISSION = Pattern.compile("<uses-permission\\s[^>]*android:name=\"([^\"]+)\"");

    // Class path entry name to its files below META-INF/mobile, aars by their file name
    private final Map<String, Map<String, byte[]>> sources = new LinkedHashMap<>();
    private final Map<String, byte[]> aars = new LinkedHashMap<>();

    @Override
    public boolean isInConfiguration(IsInConfigurationAccess access) {
        return Platform.includedIn(Platform.ANDROID.class) || Platform.includedIn(Platform.IOS.class);
    }

    @Override
    public void duringSetup(DuringSetupAccess access) {
        for (Path entry : access.getApplicationClassPath()) {
            read(entry);
        }
    }

    @Override
    public void afterImageWrite(AfterImageWriteAccess access) {
        Path image = access.getImagePath().toAbsolutePath();
        try {
            if (Platform.includedIn(Platform.ANDROID.class)) {
                writeAndroid(image);
            } else {
                writeIos(image.getParent().resolve("mobile").resolve("ios"));
            }
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not write what the host project of " + image + " needs", ioe);
        }
    }

    private void writeAndroid(Path image) throws IOException {
        String fileName = image.getFileName().toString();
        String name = fileName.substring(fileName.startsWith("lib") ? 3 : 0, fileName.lastIndexOf('.'));

        Map<String, byte[]> classes = new TreeMap<>();
        sources.forEach((source, files) -> files.forEach((path, content) -> {
            if (path.startsWith(PRECOMPILED_CLASSES) && classes.put(path.substring(PRECOMPILED_CLASSES.length()), content) != null) {
                throw new IllegalStateException("Two class path entries contain the Android class " + path);
            }
        }));
        // Attach's libraries all have the same namespace, which AGP refuses for two libraries of one app
        Set<String> permissions = new TreeSet<>(lines("android/permissions.txt"));
        Map<String, byte[]> libraries = new TreeMap<>();
        StringBuilder mergedRules = new StringBuilder();
        for (Map.Entry<String, byte[]> other : aars.entrySet()) {
            Map<String, byte[]> content = unzip(other.getValue());
            String otherManifest = new String(content.getOrDefault("AndroidManifest.xml", new byte[0]), StandardCharsets.UTF_8);
            boolean classesOnly = !otherManifest.contains("<application") && content.keySet().stream().allMatch(entry ->
                    entry.equals("AndroidManifest.xml") || entry.equals("classes.jar") || entry.equals("R.txt")
                            || entry.equals("proguard.txt") || entry.startsWith("META-INF/"));
            if (!classesOnly) {
                libraries.put(other.getKey(), other.getValue());
                continue;
            }
            if (content.containsKey("proguard.txt")) {
                mergedRules.append("\n# ").append(other.getKey()).append('\n')
                        .append(new String(content.get("proguard.txt"), StandardCharsets.UTF_8).strip()).append('\n');
            }
            unzip(content.getOrDefault("classes.jar", zip(Map.of()))).forEach((path, bytes) -> {
                if (path.endsWith(".class") && classes.put(path, bytes) != null) {
                    throw new IllegalStateException("Two class path entries contain the Android class " + path);
                }
            });
            Matcher permission = USES_PERMISSION.matcher(otherManifest);
            while (permission.find()) {
                permissions.add(permission.group(1));
            }
        }
        Map<String, String> components = new TreeMap<>();
        for (Map.Entry<String, Map<String, byte[]>> source : sources.entrySet()) {
            byte[] part = source.getValue().get(MANIFEST_PART);
            if (part != null) {
                String file = source.getKey() + "!" + MOBILE + MANIFEST_PART;
                components.put(source.getKey(), applicationChildren(file, new String(part, StandardCharsets.UTF_8)));
            }
        }

        Map<String, byte[]> library = new LinkedHashMap<>();
        library.put("AndroidManifest.xml", androidManifest(name, androidApi(), permissions, components).getBytes(StandardCharsets.UTF_8));
        library.put("classes.jar", zip(classes));
        library.put("proguard.txt", keepRules(classes.keySet()).append(mergedRules).toString().getBytes(StandardCharsets.UTF_8));
        library.put("jni/arm64-v8a/" + fileName, Files.readAllBytes(image));
        byte[] aar = zip(library);
        Files.write(image.resolveSibling(name + ".aar"), aar);
        writeRepository(image.resolveSibling("repo"), aar);
        Files.writeString(image.resolveSibling("AndroidManifest.xml.sample"), sampleManifest(fileName, classes.containsKey(FX_ACTIVITY + ".class")));

        Path directory = image.resolveSibling(name + ".aar.libs");
        clear(directory);
        for (Map.Entry<String, byte[]> other : libraries.entrySet()) {
            Files.write(directory.resolve(other.getKey()), other.getValue());
        }
        if (libraries.isEmpty()) {
            Files.delete(directory);
        } else {
            System.out.println("MobilePackageFeature: the app has to depend on " + libraries.keySet() + " in " + directory + " itself");
        }
    }

    // Module name to the children of <application> it brings, in the order of the names
    static String androidManifest(String name, String minSdk, Set<String> permissions, Map<String, String> components) {
        StringBuilder manifest = new StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
                .append("<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"us.hebi.mobile.image.")
                .append(name.replaceAll("[^A-Za-z0-9_]", "_")).append("\">\n")
                // Without one the manifest merger takes the library for a relic and adds storage and phone permissions
                .append("    <uses-sdk android:minSdkVersion=\"").append(minSdk).append("\" />\n");
        for (String permission : permissions) {
            manifest.append("    <uses-permission android:name=\"").append(permission).append("\" />\n");
        }
        manifest.append("    <application>\n        <meta-data android:name=\"us.hebi.mobile.library\" android:value=\"")
                .append(name).append("\" />\n")
                // No window of its own, the system's question or the activity it starts shows over the app's activity
                .append("        <activity android:name=\"").append(REQUEST_ACTIVITY)
                .append("\" android:theme=\"@android:style/Theme.Translucent.NoTitleBar\" android:exported=\"false\" />\n");
        components.forEach((module, children) -> {
            manifest.append("        <!-- ").append(module).append(" -->\n");
            children.lines().forEach(line -> manifest.append(line.isBlank() ? "" : "        " + line).append('\n'));
        });
        return manifest.append("    </application>\n</manifest>\n").toString();
    }

    // What a module's android/manifest.xml has inside its <application>, which only makes the file a
    // document. Comments are dropped, ${applicationId} stays for the app's build
    static String applicationChildren(String file, String content) {
        Matcher application = APPLICATION.matcher(XML_COMMENT.matcher(content).replaceAll(""));
        if (!application.find()) {
            throw new IllegalStateException(file + " has no <application> ... </application> around what the module adds to the app's");
        }
        // The generated manifest declares the android namespace and no other
        if (!ANDROID_NAMESPACE.matcher(application.group(1)).matches()) {
            throw new IllegalStateException(file + " has more than xmlns:android on <application>, whose attributes are the app's:"
                    + application.group(1));
        }
        // stripIndent counts the closing tag's line even when it is blank
        return application.group(2).stripTrailing().stripIndent().strip();
    }

    // Native code finds these classes and their members by name, which R8 does not see
    private static StringBuilder keepRules(Set<String> classFiles) {
        StringBuilder rules = new StringBuilder();
        for (String path : classFiles) {
            if (path.endsWith(".class")) {
                String name = path.substring(0, path.length() - ".class".length()).replace('/', '.');
                rules.append("-keep class ").append(name).append(" { *; }\n");
            }
        }
        return rules;
    }

    // The app's manifest is the app author's, this only shows what the launcher activity of this image looks like
    private static String sampleManifest(String image, boolean jfx) {
        String activity = jfx
                ? """
                        <!-- JavaFX renders into this activity, the value is your javafx.application.Application subclass.
                             singleTask keeps it the only one when another app opens a file with yours -->
                        <activity
                            android:name="%s"
                            android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden|uiMode"
                            android:launchMode="singleTask"
                            android:exported="true">
                            <meta-data android:name="us.hebi.mobile.ui.application" android:value="com.example.MainApplication" />
                """.formatted(FX_ACTIVITY.replace('/', '.'))
                : """
                        <!-- Your activity, which calls MobileHost.start(this) in onCreate before anything uses the library -->
                        <activity
                            android:name=".MainActivity"
                            android:exported="true">
                """;
        return """
                <?xml version="1.0" encoding="utf-8"?>
                <!-- A sample for the app that hosts %s: copy it to app/src/main/AndroidManifest.xml once, from then on it is
                     yours. The permissions of the modules and the library name are in the manifest of the generated library. -->
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">

                    <application android:label="My App">
                %s            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>

                </manifest>
                """.formatted(image, activity);
    }

    private static Map<String, byte[]> unzip(byte[] archive) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.isDirectory()) {
                    files.put(entry.getName(), zip.readAllBytes());
                }
            }
        }
        return files;
    }

    // Gradle depends on a local .aar by Maven coordinates
    private void writeRepository(Path repository, byte[] aar) throws IOException {
        clear(repository);
        String coordinates = System.getProperty("mobile.aar.coordinates");
        if (coordinates == null) {
            Files.delete(repository);
            return;
        }
        String[] gav = coordinates.split(":");
        if (gav.length != 3) {
            throw new IllegalStateException("-Dmobile.aar.coordinates wants group:artifact:version instead of " + coordinates);
        }
        StringBuilder pom = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<project xmlns=\"http://maven.apache.org/POM/4.0.0\">\n    <modelVersion>4.0.0</modelVersion>\n")
                .append("    <groupId>").append(gav[0]).append("</groupId>\n")
                .append("    <artifactId>").append(gav[1]).append("</artifactId>\n")
                .append("    <version>").append(gav[2]).append("</version>\n")
                .append("    <packaging>aar</packaging>\n</project>\n");
        Path directory = repository.resolve(gav[0].replace('.', '/')).resolve(gav[1]).resolve(gav[2]);
        Files.createDirectories(directory);
        Files.write(directory.resolve(gav[1] + "-" + gav[2] + ".aar"), aar);
        Files.writeString(directory.resolve(gav[1] + "-" + gav[2] + ".pom"), pom);
    }

    // The API level is in the name of the NDK's compiler, 21 is the lowest one for arm64
    private static String androidApi() {
        Matcher api = Pattern.compile("android(\\d+)-clang").matcher(String.valueOf(MobileLinkFeature.optionValue("CCompilerPath")));
        return api.find() ? api.group(1) : "21";
    }

    // Entries without a time, so the same input gives the same file
    private static byte[] zip(Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                ZipEntry entry = new ZipEntry(file.getKey());
                entry.setTime(0);
                zip.putNextEntry(entry);
                zip.write(file.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private void writeIos(Path directory) throws IOException {
        clear(directory);
        for (Map.Entry<String, Map<String, byte[]>> source : sources.entrySet()) {
            byte[] plist = source.getValue().get("ios/Partial-Info.plist");
            if (plist != null) {
                write(directory.resolve(source.getKey() + "-Partial-Info.plist"), plist);
            }
        }
    }

    private Set<String> lines(String path) {
        Set<String> lines = new TreeSet<>();
        for (Map<String, byte[]> files : sources.values()) {
            byte[] content = files.get(path);
            if (content != null) {
                new String(content, StandardCharsets.UTF_8).lines().map(String::strip).filter(line -> !line.isEmpty()).forEach(lines::add);
            }
        }
        return lines;
    }

    private void read(Path classPathEntry) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try {
            if (Files.isDirectory(classPathEntry)) {
                for (String name : names(classPathEntry)) {
                    if (name.startsWith(MOBILE) || name.endsWith(".aar")) {
                        add(files, name, Files.readAllBytes(classPathEntry.resolve(name)));
                    }
                }
            } else if (Files.isRegularFile(classPathEntry)) {
                try (ZipFile jar = new ZipFile(classPathEntry.toFile())) {
                    for (ZipEntry entry : jar.stream().filter(entry -> !entry.isDirectory()).toList()) {
                        if (entry.getName().startsWith(MOBILE) || entry.getName().endsWith(".aar")) {
                            try (InputStream input = jar.getInputStream(entry)) {
                                add(files, entry.getName(), input.readAllBytes());
                            }
                        }
                    }
                }
            }
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not read " + classPathEntry, ioe);
        }
        if (!files.isEmpty()) {
            sources.put(sourceName(classPathEntry), files);
        }
    }

    private void add(Map<String, byte[]> files, String name, byte[] content) {
        if (name.endsWith(".aar")) {
            String fileName = name.substring(name.lastIndexOf('/') + 1);
            if (aars.put(fileName, content) != null) {
                throw new IllegalStateException("Two class path entries contain " + fileName);
            }
        } else {
            files.put(name.substring(MOBILE.length()), content);
        }
    }

    // Every file of a class path entry, as a resource name
    private static List<String> names(Path classPathEntry) {
        try {
            if (Files.isDirectory(classPathEntry)) {
                try (Stream<Path> files = Files.walk(classPathEntry)) {
                    return files.filter(Files::isRegularFile)
                            .map(file -> classPathEntry.relativize(file).toString().replace('\\', '/'))
                            .toList();
                }
            } else if (Files.isRegularFile(classPathEntry)) {
                try (ZipFile jar = new ZipFile(classPathEntry.toFile())) {
                    return jar.stream().filter(entry -> !entry.isDirectory()).map(ZipEntry::getName).toList();
                }
            }
            return List.of();
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not list " + classPathEntry, ioe);
        }
    }

    // The jar's name, or the module directory of a target/classes in a reactor build
    private static String sourceName(Path classPathEntry) {
        Path path = classPathEntry.toAbsolutePath();
        String name = path.getFileName().toString();
        if (name.endsWith(".jar")) {
            return name.substring(0, name.length() - ".jar".length());
        }
        while (path.getParent() != null && (name.equals("classes") || name.equals("target"))) {
            path = path.getParent();
            name = path.getFileName().toString();
        }
        return name;
    }

    private static void clear(Path directory) throws IOException {
        if (Files.exists(directory)) {
            try (Stream<Path> files = Files.walk(directory)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
        }
        Files.createDirectories(directory);
    }

    private static void write(Path file, byte[] content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, content);
    }

}
