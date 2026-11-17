package us.hebi.mobile.platform.internal;

import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.hosted.Feature;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
 * next to the image, with names derived from the image's, a CamelCase name like HelloFx. On
 * Android that is one library an app depends on as a file, with the name in snake_case, hello_fx:
 * <pre>
 * &lt;name&gt;.aar                   jni/arm64-v8a/lib&lt;name&gt;.so, the image
 *                              classes.jar, the classes of android/java of all jars and
 *                              the classes of the android/*.aar files they carry
 *                              AndroidManifest.xml, the uses-permission of all android/manifest.xml
 *                              and of those .aar files, the library name as the application
 *                              meta-data us.hebi.mobile.library, and what all android/manifest.xml
 *                              have inside their &lt;application&gt;: the providers, services and
 *                              meta-data of a module
 *                              proguard.txt, a keep rule for each of those classes and the rules
 *                              of those .aar files, which R8 applies to the app
 * &lt;name&gt;.aar.libs/             the .aar files that have more than classes and permissions,
 *                              which the app has to depend on itself
 * AndroidManifest.xml.sample    an app manifest to copy once and own from then on
 * </pre>
 * On iOS it is a framework an Xcode project embeds, named like the image, HelloFx.framework for
 * HelloFx.dylib, in a directory per SDK:
 * <pre>
 * iphoneos/&lt;Name&gt;.framework     &lt;Name&gt;, the image as @rpath/&lt;Name&gt;.framework/&lt;Name&gt;
 * (iphonesimulator/ for the      Headers/, the image's header and every native/include/*.h
 * simulator)                     Modules/module.modulemap, the module of those headers
 *                                Info.plist
 * mobile/ios/Info.plist.sample   an app Info.plist with the keys of all ios/Partial-Info.plist,
 *                                and -Dmobile.app.languages as its localizations, to copy once and
 *                                own from then on
 * </pre>
 * The Dalvik sources of all jars are compiled together, against the android.jar of the newest
 * platform in the SDK that -Dmobile.android.sdk names and the libraries of -Dmobile.android.classpath.
 * The native sources are MobileLinkFeature's.
 * <p>
 * Named in --features, not API.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class MobilePackageFeature implements Feature {

    private static final String MOBILE = "META-INF/mobile/";
    private static final String DALVIK_SOURCES = "android/java/";
    private static final String ANDROID_LIBRARIES = "android/";
    private static final String MANIFEST_PART = "android/manifest.xml";
    private static final Pattern MANIFEST = Pattern.compile("<manifest\\b([^>]*)>(.*)</manifest>", Pattern.DOTALL);
    private static final Pattern APPLICATION = Pattern.compile("<application\\b([^>]*)>(.*)</application>", Pattern.DOTALL);
    private static final Pattern ANDROID_NAMESPACE = Pattern.compile("(\\s+xmlns:android=\"[^\"]*\")?\\s*");
    private static final Pattern XML_COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final String FX_ACTIVITY = "us/hebi/mobilefx/host/android/FxActivity";
    private static final String REQUEST_ACTIVITY = "us.hebi.mobile.platform.android.RequestActivity";
    private static final Pattern USES_PERMISSION = Pattern.compile("<uses-permission\\s[^>]*android:name=\"([^\"]+)\"");
    private static final String IOS_HEADERS = "native/include/";
    private static final String PARTIAL_INFO_PLIST = "ios/Partial-Info.plist";
    private static final Pattern PLATFORM = Pattern.compile("android-(\\d+)(?:\\.(\\d+))?");
    private static final Pattern NDK_COMPILER = Pattern.compile("-android(\\d+)-clang");

    // Class path entry name to its files below META-INF/mobile, aars by their file name
    private final Map<String, Map<String, byte[]>> sources = new LinkedHashMap<>();
    private final Map<String, byte[]> aars = new LinkedHashMap<>();
    private final Map<String, byte[]> dalvikClasses = new TreeMap<>();

    @Override
    public boolean isInConfiguration(IsInConfigurationAccess access) {
        return Platform.includedIn(Platform.ANDROID.class) || Platform.includedIn(Platform.IOS.class);
    }

    @Override
    public void duringSetup(DuringSetupAccess access) {
        for (Path entry : access.getApplicationClassPath()) {
            read(entry);
        }
        if (Platform.includedIn(Platform.ANDROID.class)) {
            try {
                compileDalvikClasses();
            } catch (IOException ioe) {
                throw new UncheckedIOException("Could not compile the Dalvik classes", ioe);
            }
        }
    }

    // One javac run for all jars, so the modules see the base's classes. Java 8's API from the JDK, android.* from android.jar,
    // the host's libraries from -Dmobile.android.classpath
    private void compileDalvikClasses() throws IOException {
        Map<String, byte[]> javaSources = new TreeMap<>();
        Set<String> owners = new TreeSet<>();
        sources.forEach((source, files) -> files.forEach((path, content) -> {
            if (path.startsWith(DALVIK_SOURCES) && path.endsWith(".java")) {
                owners.add(source);
                if (javaSources.put(path.substring(DALVIK_SOURCES.length()), content) != null) {
                    throw new IllegalStateException("Two class path entries contain the Dalvik source " + path);
                }
            }
        }));
        if (javaSources.isEmpty()) {
            return;
        }
        Path androidJar = androidJar(owners);
        Path directory = Files.createTempDirectory("mobile-dalvik");
        try {
            Path sourceDirectory = directory.resolve("sources");
            Path classDirectory = directory.resolve("classes");
            String classPath = javacClassPath(androidJar, System.getProperty("mobile.android.classpath"), directory.resolve("libraries"));
            List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "javac").toString(),
                    "--release", "8", "-Xlint:-options", "-classpath", classPath, "-d", classDirectory.toString()));
            for (Map.Entry<String, byte[]> source : javaSources.entrySet()) {
                Path file = sourceDirectory.resolve(source.getKey());
                write(file, source.getValue());
                command.add(file.toString());
            }
            run(command.toArray(String[]::new));
            for (String name : names(classDirectory)) {
                dalvikClasses.put(name, Files.readAllBytes(classDirectory.resolve(name)));
            }
        } finally {
            clear(directory);
            Files.delete(directory);
        }
    }

    // The android.jar of the newest platform in the SDK that -Dmobile.android.sdk names
    private static Path androidJar(Set<String> owners) throws IOException {
        String sdk = System.getProperty("mobile.android.sdk");
        Path platforms = Path.of(sdk == null ? "" : sdk, "platforms");
        if (sdk == null || !Files.isDirectory(platforms)) {
            throw new IllegalStateException("The Dalvik classes of " + owners + " need -Dmobile.android.sdk=<an Android SDK>"
                    + " in the image's build arguments, instead of " + sdk);
        }
        try (Stream<Path> list = Files.list(platforms)) {
            return list.filter(platform -> apiLevel(platform) >= 0)
                    .map(platform -> platform.resolve("android.jar"))
                    .filter(Files::isRegularFile)
                    .max(Comparator.comparingInt(jar -> apiLevel(jar.getParent())))
                    .orElseThrow(() -> new IllegalStateException("The Android SDK " + sdk + " has no platforms/android-<api>/android.jar"));
        }
    }

    /**
     * android.jar and the Android libraries that -Dmobile.android.classpath names, jars and aars separated as a class
     * path is, which the Dalvik sources compile against but which stay out of the generated library: the app's host
     * depends on them, as it does on ARCore. An aar's classes.jar is extracted into the directory.
     */
    static String javacClassPath(Path androidJar, String libraries, Path directory) throws IOException {
        List<String> entries = new ArrayList<>(List.of(androidJar.toString()));
        if (libraries != null) {
            for (String library : libraries.split(File.pathSeparator)) {
                if (library.isBlank()) {
                    continue;
                }
                Path file = Path.of(library.strip());
                if (!Files.isRegularFile(file)) {
                    throw new IllegalStateException("-Dmobile.android.classpath names " + file + ", which is no file");
                }
                if (!file.getFileName().toString().endsWith(".aar")) {
                    entries.add(file.toString());
                    continue;
                }
                try (ZipFile aar = new ZipFile(file.toFile())) {
                    ZipEntry classes = aar.getEntry("classes.jar");
                    if (classes != null) {
                        Path jar = directory.resolve(entries.size() + "-" + file.getFileName() + ".jar");
                        try (InputStream in = aar.getInputStream(classes)) {
                            write(jar, in.readAllBytes());
                        }
                        entries.add(jar.toString());
                    }
                }
            }
        }
        return String.join(File.pathSeparator, entries);
    }

    // android-36.1 as 36001, -1 for a preview or extension platform
    private static int apiLevel(Path platform) {
        Matcher api = PLATFORM.matcher(platform.getFileName().toString());
        return api.matches() ? Integer.parseInt(api.group(1)) * 1000 + (api.group(2) == null ? 0 : Integer.parseInt(api.group(2))) : -1;
    }

    @Override
    public void afterImageWrite(AfterImageWriteAccess access) {
        Path image = access.getImagePath().toAbsolutePath();
        try {
            if (Platform.includedIn(Platform.ANDROID.class)) {
                writeAndroid(image);
            } else {
                writeIos(image);
            }
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not write what the host project of " + image + " needs", ioe);
        }
    }

    private static String androidLibrary(Path image) {
        return "lib" + snakeCase(baseName(image)) + ".so";
    }

    private static String baseName(Path image) {
        String fileName = image.getFileName().toString();
        return fileName.substring(0, fileName.lastIndexOf('.'));
    }

    // HelloFx to hello_fx, HTTPServer to http_server, Mp3Player to mp3_player, lowercase stays as is
    static String snakeCase(String name) {
        StringBuilder snake = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (i > 0 && Character.isUpperCase(c)) {
                char before = name.charAt(i - 1);
                boolean acronymEnd = Character.isUpperCase(before) && i + 1 < name.length() && Character.isLowerCase(name.charAt(i + 1));
                if (Character.isLowerCase(before) || Character.isDigit(before) || acronymEnd) {
                    snake.append('_');
                }
            }
            snake.append(Character.toLowerCase(c));
        }
        return snake.toString();
    }

    private void writeAndroid(Path image) throws IOException {
        String name = snakeCase(baseName(image));
        String fileName = androidLibrary(image);

        Map<String, byte[]> classes = new TreeMap<>(dalvikClasses);
        // .aar files with only classes and permissions are merged, because they often share a namespace, which AGP refuses for two libraries of one app
        Set<String> permissions = new TreeSet<>();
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
            permissions.addAll(permissions(otherManifest));
        }
        Map<String, String> components = new TreeMap<>();
        for (Map.Entry<String, Map<String, byte[]>> source : sources.entrySet()) {
            byte[] part = source.getValue().get(MANIFEST_PART);
            if (part != null) {
                String file = source.getKey() + "!" + MOBILE + MANIFEST_PART;
                String manifest = manifestChildren(file, new String(part, StandardCharsets.UTF_8));
                permissions.addAll(permissions(manifest));
                String children = applicationChildren(file, manifest);
                if (!children.isEmpty()) {
                    components.put(source.getKey(), children);
                }
            }
        }

        Map<String, byte[]> library = new LinkedHashMap<>();
        library.put("AndroidManifest.xml", androidManifest(name, androidMinSdk(), permissions, components).getBytes(StandardCharsets.UTF_8));
        library.put("classes.jar", zip(classes));
        library.put("proguard.txt", keepRules(classes.keySet()).append(mergedRules).toString().getBytes(StandardCharsets.UTF_8));
        library.put("jni/arm64-v8a/" + fileName, Files.readAllBytes(image));
        Files.write(image.resolveSibling(name + ".aar"), zip(library));
        Files.writeString(image.resolveSibling("AndroidManifest.xml.sample"), sampleManifest(fileName, classes.containsKey(FX_ACTIVITY + ".class"),
                (String) MobileLinkFeature.optionValue("Class")));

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

    // What a module's android/manifest.xml has inside its <manifest>, without comments
    static String manifestChildren(String file, String content) {
        Matcher manifest = MANIFEST.matcher(XML_COMMENT.matcher(content).replaceAll(""));
        if (!manifest.find()) {
            throw new IllegalStateException(file + " has no <manifest> ... </manifest> around the permissions and the <application>"
                    + " the module adds to the app's");
        }
        if (!ANDROID_NAMESPACE.matcher(manifest.group(1)).matches()) {
            throw new IllegalStateException(file + " has more than xmlns:android on <manifest>, whose attributes are the app's:"
                    + manifest.group(1));
        }
        return manifest.group(2);
    }

    // The uses-permission names of a manifest
    static Set<String> permissions(String manifest) {
        Set<String> names = new TreeSet<>();
        Matcher permission = USES_PERMISSION.matcher(manifest);
        while (permission.find()) {
            names.add(permission.group(1));
        }
        return names;
    }

    // What a module's <manifest> has inside its <application>, if it has one. ${applicationId} stays for the app's build
    static String applicationChildren(String file, String manifest) {
        Matcher application = APPLICATION.matcher(manifest);
        if (!application.find()) {
            return "";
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
    static String sampleManifest(String image, boolean jfx, String mainClass) {
        String activity = jfx
                ? """
                        <!-- JavaFX renders into this activity, the value is the image's main class.
                             singleTask keeps it the only one when another app opens a file with yours -->
                        <activity
                            android:name="%s"
                            android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden|uiMode|fontScale"
                            android:launchMode="singleTask"
                            android:exported="true">
                            <meta-data android:name="us.hebi.mobilefx.application" android:value="%s" />
                """.formatted(FX_ACTIVITY.replace('/', '.'), mainClass.isEmpty() ? "com.example.MyApp" : mainClass)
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

    // The API level of the NDK compiler the image is linked with, e.g. 29 of aarch64-linux-android29-clang
    private static String androidMinSdk() {
        Object compiler = MobileLinkFeature.optionValue("CCompilerPath");
        Matcher level = compiler == null ? null : NDK_COMPILER.matcher(Path.of(compiler.toString()).getFileName().toString());
        if (level == null || !level.find()) {
            throw new IllegalStateException("The Android library takes its minSdk from -H:CCompilerPath, which has to be an"
                    + " NDK compiler such as aarch64-linux-android29-clang, not " + compiler);
        }
        return level.group(1);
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

    private void writeIos(Path image) throws IOException {
        String fileName = image.getFileName().toString();
        String name = baseName(image);
        boolean simulator = MobileLinkFeature.osDirectory().equals("ios-simulator");
        Path target = image.getParent();

        Path framework = target.resolve(simulator ? "iphonesimulator" : "iphoneos").resolve(name + ".framework");
        clear(framework);
        Path binary = framework.resolve(name);
        Files.copy(image, binary);
        // Apps find the library as the framework's binary
        run("install_name_tool", "-id", "@rpath/" + name + ".framework/" + name, binary.toString());
        Path headers = framework.resolve("Headers");
        write(headers.resolve("graal_isolate.h"), Files.readAllBytes(target.resolve("graal_isolate.h")));
        // A framework module resolves the sibling header only with quotes
        Files.writeString(headers.resolve(name + ".h"), Files.readString(target.resolve(name + ".h"))
                .replace("#include <graal_isolate.h>", "#include \"graal_isolate.h\""));
        Map<String, byte[]> included = new TreeMap<>();
        sources.values().forEach(files -> files.forEach((path, content) -> {
            if (path.startsWith(IOS_HEADERS) && path.indexOf('/', IOS_HEADERS.length()) < 0 && included.put(path.substring(IOS_HEADERS.length()), content) != null) {
                throw new IllegalStateException("Two class path entries contain the header " + path);
            }
        }));
        for (Map.Entry<String, byte[]> header : included.entrySet()) {
            write(headers.resolve(header.getKey()), header.getValue());
        }
        StringBuilder modules = new StringBuilder("framework module ").append(name).append(" {\n    header \"").append(name).append(".h\"\n");
        included.keySet().forEach(header -> modules.append("    header \"").append(header).append("\"\n"));
        write(framework.resolve("Modules").resolve("module.modulemap"), modules.append("    export *\n}\n").toString().getBytes(StandardCharsets.UTF_8));
        Files.writeString(framework.resolve("Info.plist"), frameworkPlist(name, simulator ? "iPhoneSimulator" : "iPhoneOS"));

        Map<String, byte[]> fragments = new TreeMap<>();
        sources.forEach((source, files) -> {
            if (files.containsKey(PARTIAL_INFO_PLIST)) {
                fragments.put(source, files.get(PARTIAL_INFO_PLIST));
            }
        });
        Path directory = target.resolve("mobile").resolve("ios");
        clear(directory);
        Files.writeString(directory.resolve("Info.plist.sample"), infoPlist(fileName, System.getProperty("mobile.app.languages", ""), fragments));
    }

    private static String frameworkPlist(String name, String platform) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <plist version="1.0">
                <dict>
                    <key>CFBundleExecutable</key>
                    <string>%1$s</string>
                    <key>CFBundleIdentifier</key>
                    <string>us.hebi.mobile.image.%1$s</string>
                    <key>CFBundleName</key>
                    <string>%1$s</string>
                    <key>CFBundlePackageType</key>
                    <string>FMWK</string>
                    <key>CFBundleShortVersionString</key>
                    <string>1.0</string>
                    <key>CFBundleVersion</key>
                    <string>1</string>
                    <key>CFBundleSupportedPlatforms</key>
                    <array>
                        <string>%2$s</string>
                    </array>
                    <key>MinimumOSVersion</key>
                    <string>%3$s</string>
                </dict>
                </plist>
                """.formatted(name, platform, MobileLinkFeature.iosMinimum());
    }

    // The top-level keys of the modules' Partial-Info.plist by class path entry name, of a key in several the one of
    // the last name. The app's Info.plist is the app author's, this only shows what the modules ask for. The declared
    // languages go first as CFBundleLocalizations, without which iOS takes the app as English only
    static String infoPlist(String image, String languages, Map<String, byte[]> fragments) {
        Map<String, Element> entries = new LinkedHashMap<>();
        fragments.forEach((source, fragment) -> {
            Element dict = topDict(source + "!" + MOBILE + PARTIAL_INFO_PLIST, fragment);
            Element key = null;
            for (Node node = dict.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node instanceof Element element) {
                    if (key == null) {
                        key = element;
                    } else {
                        entries.put(key.getTextContent().strip(), element);
                        key = null;
                    }
                }
            }
        });
        StringBuilder plist = new StringBuilder("""
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <!-- A sample for the app that hosts %s: copy it into the Xcode project once as the target's Info.plist
                     (INFOPLIST_FILE), from then on it is yours, the wording of the usage descriptions too. Xcode merges it
                     with the keys the build settings generate. -->
                <plist version="1.0">
                <dict>
                """.formatted(image));
        List<Locale> localizations = AppLanguages.tags(languages);
        if (!localizations.isEmpty()) {
            plist.append("    <key>CFBundleLocalizations</key>\n    <array>\n");
            localizations.forEach(language -> plist.append("        <string>").append(language.toLanguageTag()).append("</string>\n"));
            plist.append("    </array>\n");
        }
        entries.forEach((key, value) -> {
            if (key.endsWith("UsageDescription") && value.getTextContent().isBlank()) {
                System.out.println("MobilePackageFeature: App Store review rejects the empty " + key + " of a module");
            }
            plist.append("    <key>").append(escape(key)).append("</key>\n");
            appendValue(plist, value, "    ");
        });
        return plist.append("</dict>\n</plist>\n").toString();
    }

    private static Element topDict(String file, byte[] fragment) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            // the DOCTYPE names Apple's DTD, which needs no download
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            Element plist = factory.newDocumentBuilder().parse(new ByteArrayInputStream(fragment)).getDocumentElement();
            for (Node node = plist.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node instanceof Element dict && dict.getTagName().equals("dict")) {
                    return dict;
                }
            }
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new IllegalStateException(file + " is not a property list", e);
        }
        throw new IllegalStateException(file + " has no <dict> of keys for the app's Info.plist");
    }

    // A value with what it contains, one element per line
    private static void appendValue(StringBuilder plist, Element value, String indent) {
        List<Element> children = new ArrayList<>();
        for (Node node = value.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element child) {
                children.add(child);
            }
        }
        String tag = value.getTagName();
        if (tag.equals("array") || tag.equals("dict")) {
            if (children.isEmpty()) {
                plist.append(indent).append('<').append(tag).append("/>\n");
                return;
            }
            plist.append(indent).append('<').append(tag).append(">\n");
            children.forEach(child -> appendValue(plist, child, indent + "    "));
            plist.append(indent).append("</").append(tag).append(">\n");
        } else if (tag.equals("true") || tag.equals("false")) {
            plist.append(indent).append('<').append(tag).append("/>\n");
        } else {
            plist.append(indent).append('<').append(tag).append('>').append(escape(value.getTextContent())).append("</").append(tag).append(">\n");
        }
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static void run(String... command) throws IOException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        try {
            if (process.waitFor() != 0) {
                throw new IOException(String.join(" ", command) + " failed\n" + output);
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while running " + command[0], ie);
        }
    }

    private void read(Path classPathEntry) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try {
            if (Files.isDirectory(classPathEntry)) {
                for (String name : names(classPathEntry)) {
                    if (name.startsWith(MOBILE)) {
                        add(files, name, Files.readAllBytes(classPathEntry.resolve(name)));
                    }
                }
            } else if (Files.isRegularFile(classPathEntry)) {
                try (ZipFile jar = new ZipFile(classPathEntry.toFile())) {
                    for (ZipEntry entry : jar.stream().filter(entry -> !entry.isDirectory()).toList()) {
                        if (entry.getName().startsWith(MOBILE)) {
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

    // An aar counts only directly in android/
    private void add(Map<String, byte[]> files, String name, byte[] content) {
        String path = name.substring(MOBILE.length());
        if (path.startsWith(ANDROID_LIBRARIES) && path.endsWith(".aar") && path.indexOf('/', ANDROID_LIBRARIES.length()) < 0) {
            String fileName = path.substring(ANDROID_LIBRARIES.length());
            if (aars.put(fileName, content) != null) {
                throw new IllegalStateException("Two class path entries contain " + fileName);
            }
        } else {
            files.put(path, content);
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
    static String sourceName(Path classPathEntry) {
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
