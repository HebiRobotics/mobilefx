package us.hebi.mobile.platform;

import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.hosted.Feature;
import org.graalvm.nativeimage.hosted.RuntimeClassInitialization;
import org.graalvm.nativeimage.hosted.RuntimeJNIAccess;
import org.graalvm.nativeimage.hosted.RuntimeReflection;
import org.graalvm.nativeimage.hosted.RuntimeResourceAccess;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
 * Reads what a jar in the Attach jar layout carries under META-INF/substrate. The
 * files in config/ (reflectionconfig.json, jniconfig.json, resourceconfig.json, resourcebundles,
 * initbuildtime, each also as &lt;name&gt;-&lt;arch&gt;-&lt;os&gt; for one target) are registered
 * with the image. What belongs to the host project is put next to the image. On Android that is
 * one library an app depends on as a file, for an image lib&lt;name&gt;.so:
 * <pre>
 * &lt;name&gt;.aar                   jni/arm64-v8a/lib&lt;name&gt;.so, the image
 *                              classes.jar, dalvik/precompiled/classes of all jars and the
 *                              classes of the .aar files they carry
 *                              AndroidManifest.xml, the permissions of all
 *                              dalvik/android-permissions.txt and of those .aar files, the
 *                              library name as the application meta-data us.hebi.mobile.library,
 *                              and what all dalvik/android-manifest.xml have inside their
 *                              &lt;application&gt;: the providers, services and meta-data of a module
 *                              proguard.txt, a keep rule for each of those classes and the rules
 *                              of those .aar files, which R8 applies to the app
 * &lt;name&gt;.aar.libs/             the .aar files that have more than classes and permissions,
 *                              which the app has to depend on itself
 * AndroidManifest.xml.sample    an app manifest to copy once and own from then on
 * repo/                        the same library as a Maven repository, whose pom lists the
 *                              dependencies of all dalvik/android-dependencies.txt. Written
 *                              when the build passes -Dmobile.aar.coordinates=group:artifact:version
 * </pre>
 * On iOS it is attach/ios/&lt;jar&gt;-Partial-Info.plist for each ios/Partial-Info.plist, in a
 * directory that every build rewrites. The native archives are MobileLinkFeature's.
 * <p>
 * Named in --features, not API.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class MobilePackageFeature implements Feature {

    private static final String SUBSTRATE = "META-INF/substrate/";
    private static final String PRECOMPILED_CLASSES = "dalvik/precompiled/classes/";
    // Not a name of Substrate, whose modules bring components in an .aar of their own
    private static final String MANIFEST_PART = "dalvik/android-manifest.xml";
    private static final Pattern APPLICATION = Pattern.compile("<application\\b([^>]*)>(.*)</application>", Pattern.DOTALL);
    private static final Pattern ANDROID_NAMESPACE = Pattern.compile("(\\s+xmlns:android=\"[^\"]*\")?\\s*");
    private static final Pattern XML_COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Set<String> BULK_KEYS = Set.of("allDeclaredConstructors", "allPublicConstructors",
            "allDeclaredMethods", "allPublicMethods", "allDeclaredFields", "allPublicFields",
            "allDeclaredClasses", "allPublicClasses");
    private static final String FX_ACTIVITY = "us/hebi/mobile/ui/host/android/FxActivity";
    private static final String REQUEST_ACTIVITY = "us.hebi.mobile.platform.android.RequestActivity";
    private static final Pattern USES_PERMISSION = Pattern.compile("<uses-permission\\s[^>]*android:name=\"([^\"]+)\"");
    private static final Pattern GRADLE_DEPENDENCY = Pattern.compile("(\\w+)\\s*\\(?\\s*['\"]([^:'\"]+):([^:'\"]+):([^:'\"]+)['\"]\\s*\\)?");
    private static final Map<String, Class<?>> PRIMITIVES = Map.of("boolean", boolean.class, "byte", byte.class,
            "char", char.class, "short", short.class, "int", int.class, "long", long.class, "float", float.class,
            "double", double.class);

    // Class path entry name to its files below META-INF/substrate, aars by their file name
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
        for (String name : lines("config/initbuildtime")) {
            RuntimeClassInitialization.initializeAtBuildTime(name);
        }
    }

    @Override
    public void beforeAnalysis(BeforeAnalysisAccess access) {
        configFiles("config/reflectionconfig", ".json").forEach((file, content) -> {
            for (Map<String, Object> type : new Json(file, content).objects()) {
                register(access, file, type, false);
            }
        });
        configFiles("config/jniconfig", ".json").forEach((file, content) -> {
            for (Map<String, Object> type : new Json(file, content).objects()) {
                register(access, file, type, true);
            }
        });
        Module module = access.getApplicationClassLoader().getUnnamedModule();
        for (String bundle : lines("config/resourcebundles")) {
            RuntimeResourceAccess.addResourceBundle(module, bundle);
        }
        registerResources(access, module);
    }

    @Override
    public void afterImageWrite(AfterImageWriteAccess access) {
        Path image = access.getImagePath().toAbsolutePath();
        try {
            if (Platform.includedIn(Platform.ANDROID.class)) {
                writeAndroid(image);
            } else {
                writeIos(image.getParent().resolve("attach").resolve("ios"));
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
        Set<String> permissions = new TreeSet<>(lines("dalvik/android-permissions.txt"));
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
                String file = source.getKey() + "!" + SUBSTRATE + MANIFEST_PART;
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

    // What a module's dalvik/android-manifest.xml has inside its <application>, which only makes the file a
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

    // Gradle resolves the pom's dependencies with the library, which a plain file cannot ask for
    private void writeRepository(Path repository, byte[] aar) throws IOException {
        Set<String> dependencies = lines("dalvik/android-dependencies.txt");
        clear(repository);
        String coordinates = System.getProperty("mobile.aar.coordinates");
        if (coordinates == null) {
            Files.delete(repository);
            if (!dependencies.isEmpty()) {
                System.out.println("MobilePackageFeature: without -Dmobile.aar.coordinates the app has to add " + dependencies);
            }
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
                .append("    <packaging>aar</packaging>\n    <dependencies>\n");
        for (String line : dependencies) {
            // Substrate pastes the lines into a Gradle file: implementation 'group:artifact:version'
            Matcher dependency = GRADLE_DEPENDENCY.matcher(line);
            if (!dependency.matches()) {
                throw new IllegalStateException("Could not read the Android dependency " + line);
            }
            pom.append("        <dependency>\n")
                    .append("            <groupId>").append(dependency.group(2)).append("</groupId>\n")
                    .append("            <artifactId>").append(dependency.group(3)).append("</artifactId>\n")
                    .append("            <version>").append(dependency.group(4)).append("</version>\n")
                    .append("            <scope>").append(dependency.group(1).equals("api") ? "compile" : "runtime").append("</scope>\n")
                    .append("        </dependency>\n");
        }
        pom.append("    </dependencies>\n</project>\n");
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

    private void registerResources(BeforeAnalysisAccess access, Module module) {
        List<Pattern> patterns = new ArrayList<>();
        configFiles("config/resourceconfig", ".json").forEach((file, content) -> {
            // Substrate takes the lines that are a pattern and nothing else of the file
            for (String line : content.lines().map(String::strip).filter(line -> line.startsWith("{\"pattern\"")).toList()) {
                patterns.add(Pattern.compile((String) new Json(file, line).objects().get(0).get("pattern")));
            }
        });
        if (patterns.isEmpty()) {
            return;
        }
        // The public API takes resource names, so the patterns are resolved against the class path here
        for (Path entry : access.getApplicationClassPath()) {
            for (String name : names(entry)) {
                if (patterns.stream().anyMatch(pattern -> pattern.matcher(name).matches())) {
                    RuntimeResourceAccess.addResource(module, name);
                }
            }
        }
    }

    private static void register(FeatureAccess access, String file, Map<String, Object> type, boolean jni) {
        for (String key : type.keySet()) {
            if (!key.equals("name") && !key.equals("methods") && !key.equals("fields") && !BULK_KEYS.contains(key)) {
                throw new IllegalStateException(file + " uses \"" + key + "\", which MobilePackageFeature does not know");
            }
        }
        String name = (String) type.get("name");
        Class<?> clazz = access.findClassByName(name);
        if (clazz == null) {
            System.out.println("MobilePackageFeature: " + file + " names " + name + ", which is not on the class path");
            return;
        }
        try {
            register(jni, clazz);
            for (Object method : list(type.get("methods"))) {
                register(jni, executables(access, clazz, (Map<?, ?>) method));
            }
            for (Object field : list(type.get("fields"))) {
                register(jni, clazz.getDeclaredField((String) ((Map<?, ?>) field).get("name")));
            }
            if (isSet(type, "allDeclaredConstructors")) {
                register(jni, clazz.getDeclaredConstructors());
            }
            if (isSet(type, "allPublicConstructors")) {
                register(jni, clazz.getConstructors());
            }
            if (isSet(type, "allDeclaredMethods")) {
                register(jni, clazz.getDeclaredMethods());
            }
            if (isSet(type, "allPublicMethods")) {
                register(jni, clazz.getMethods());
            }
            if (isSet(type, "allDeclaredFields")) {
                register(jni, clazz.getDeclaredFields());
            }
            if (isSet(type, "allPublicFields")) {
                register(jni, clazz.getFields());
            }
            if (isSet(type, "allDeclaredClasses")) {
                register(jni, clazz.getDeclaredClasses());
            }
            if (isSet(type, "allPublicClasses")) {
                register(jni, clazz.getClasses());
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new IllegalStateException(file + " names a member of " + name + " that does not exist", e);
        }
    }

    // Without parameterTypes every method of that name, as in native-image's own files
    private static Executable[] executables(FeatureAccess access, Class<?> clazz, Map<?, ?> method) throws ReflectiveOperationException {
        String name = (String) method.get("name");
        boolean constructor = name.equals("<init>");
        if (method.get("parameterTypes") == null) {
            Stream<Executable> all = constructor ? Stream.of(clazz.getDeclaredConstructors()) : Stream.of(clazz.getDeclaredMethods());
            return all.filter(executable -> constructor || executable.getName().equals(name)).toArray(Executable[]::new);
        }
        List<Class<?>> parameters = new ArrayList<>();
        for (Object parameter : list(method.get("parameterTypes"))) {
            parameters.add(type(access, (String) parameter));
        }
        Class<?>[] types = parameters.toArray(Class<?>[]::new);
        return new Executable[]{constructor ? clazz.getDeclaredConstructor(types) : clazz.getDeclaredMethod(name, types)};
    }

    private static Class<?> type(FeatureAccess access, String name) throws ClassNotFoundException {
        if (name.endsWith("[]")) {
            return type(access, name.substring(0, name.length() - 2)).arrayType();
        }
        Class<?> primitive = PRIMITIVES.get(name);
        Class<?> type = primitive != null ? primitive : access.findClassByName(name);
        if (type == null) {
            throw new ClassNotFoundException(name);
        }
        return type;
    }

    private static void register(boolean jni, Class<?>... classes) {
        if (jni) {
            RuntimeJNIAccess.register(classes);
        } else {
            RuntimeReflection.register(classes);
        }
    }

    private static void register(boolean jni, Executable... executables) {
        if (jni) {
            RuntimeJNIAccess.register(executables);
        } else {
            RuntimeReflection.register(executables);
        }
    }

    private static void register(boolean jni, Field... fields) {
        if (jni) {
            RuntimeJNIAccess.register(fields);
        } else {
            RuntimeReflection.register(fields);
        }
    }

    private static boolean isSet(Map<String, Object> type, String key) {
        return Boolean.TRUE.equals(type.get(key));
    }

    private static List<?> list(Object value) {
        return value == null ? List.of() : (List<?>) value;
    }

    // The generic file and the one of this target, "<source>!<path>" to content
    private Map<String, String> configFiles(String path, String extension) {
        Map<String, String> result = new LinkedHashMap<>();
        sources.forEach((source, files) -> {
            for (String name : List.of(path + extension, path + "-" + target() + extension)) {
                byte[] content = files.get(name);
                if (content != null) {
                    result.put(source + "!" + SUBSTRATE + name, new String(content, StandardCharsets.UTF_8));
                }
            }
        });
        return result;
    }

    private Set<String> lines(String path) {
        Set<String> lines = new TreeSet<>();
        for (String content : configFiles(path, "").values()) {
            content.lines().map(String::strip).filter(line -> !line.isEmpty()).forEach(lines::add);
        }
        return lines;
    }

    // Substrate's names. Its simulator is x86_64-ios, the arm64 one reads the files of the device
    private static String target() {
        return Platform.includedIn(Platform.ANDROID.class) ? "aarch64-android" : "arm64-ios";
    }

    private void read(Path classPathEntry) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try {
            if (Files.isDirectory(classPathEntry)) {
                for (String name : names(classPathEntry)) {
                    if (name.startsWith(SUBSTRATE) || name.endsWith(".aar")) {
                        add(files, name, Files.readAllBytes(classPathEntry.resolve(name)));
                    }
                }
            } else if (Files.isRegularFile(classPathEntry)) {
                try (ZipFile jar = new ZipFile(classPathEntry.toFile())) {
                    for (ZipEntry entry : jar.stream().filter(entry -> !entry.isDirectory()).toList()) {
                        if (entry.getName().startsWith(SUBSTRATE) || entry.getName().endsWith(".aar")) {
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
            files.put(name.substring(SUBSTRATE.length()), content);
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

    /**
     * As much of JSON as the config files use: objects, arrays, strings, booleans. Substrate
     * concatenates the files, so the top level is objects with or without the array around them.
     */
    private static final class Json {

        Json(String file, String text) {
            this.file = file;
            this.text = text;
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> objects() {
            List<Map<String, Object>> objects = new ArrayList<>();
            for (skip("[,]"); position < text.length(); skip("[,]")) {
                objects.add((Map<String, Object>) value());
            }
            return objects;
        }

        private Object value() {
            skip("");
            char c = peek();
            if (c == '{') {
                position++;
                Map<String, Object> object = new LinkedHashMap<>();
                for (skip(","); peek() != '}'; skip(",")) {
                    String key = string();
                    skip(":");
                    object.put(key, value());
                }
                position++;
                return object;
            } else if (c == '[') {
                position++;
                List<Object> array = new ArrayList<>();
                for (skip(","); peek() != ']'; skip(",")) {
                    array.add(value());
                }
                position++;
                return array;
            } else if (c == '"') {
                return string();
            } else if (text.startsWith("true", position)) {
                position += 4;
                return true;
            } else if (text.startsWith("false", position)) {
                position += 5;
                return false;
            }
            throw error();
        }

        private String string() {
            if (peek() != '"') {
                throw error();
            }
            StringBuilder sb = new StringBuilder();
            for (position++; peek() != '"'; position++) {
                if (peek() == '\\') {
                    position++;
                }
                sb.append(peek());
            }
            position++;
            return sb.toString();
        }

        private char peek() {
            if (position >= text.length()) {
                throw error();
            }
            return text.charAt(position);
        }

        private void skip(String separators) {
            while (position < text.length() && (Character.isWhitespace(text.charAt(position)) || separators.indexOf(text.charAt(position)) >= 0)) {
                position++;
            }
        }

        private IllegalStateException error() {
            return new IllegalStateException("Could not read " + file + " at character " + position);
        }

        private final String file;
        private final String text;
        private int position;

    }

}
