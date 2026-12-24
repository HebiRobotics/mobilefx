package us.hebi.mobile.platform.internal;

import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.hosted.Feature;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Collects the files that each jar has for the host project under META-INF/mobile/&lt;os&gt;, and writes them next to
 * the image. The names in the output are derived from the name of the image, which is in CamelCase like HelloFx.
 * <p>
 * On Android the result is a Gradle library module that the app includes as the project :mobile. The image and the
 * library have the name in snake_case (hello_fx):
 * <pre>
 * android/                     build.gradle.kts, the library with the compileSdk and minSdk of the image, and the
 *                              Android libraries of all android/dependencies.txt as its dependencies
 *                              consumer-rules.pro, a keep rule for each Dalvik class, which R8 applies to the app
 *                              src/main/java/, the android/java of all jars
 *                              src/main/jniLibs/arm64-v8a/lib&lt;name&gt;.so, the image
 *                              src/main/AndroidManifest.xml with the uses-permission of all android/manifest.xml,
 *                              the library name as the application meta-data us.hebi.mobile.library, the main
 *                              class as us.hebi.mobile.main, and the contents of the &lt;application&gt; of all
 *                              android/manifest.xml. These are the providers, services, and meta-data of a module,
 *                              and for mobilefx-host the launcher activity FxActivity. ${mobile.&lt;name&gt;} is
 *                              replaced with -Dmobile.&lt;name&gt; of the image build. An &lt;intent-filter&gt; with
 *                              an unset property is left out, such as the one of MobileBrowser that needs
 *                              -Dmobile.browser.callbackScheme
 * </pre>
 * The Gradle project of the app goes to android/ in -Dmobile.bundle.dir, which is the directory of the app. It has
 * settings.gradle.kts, build.gradle.kts, app/, the Gradle wrapper, and gradle.properties. The properties are
 * applicationId (-Dmobile.app.id, or else the package of the main class), label (-Dmobile.app.label, or else the name
 * of the image), minSdk, compileSdk, and targetSdk. Only missing files are written, because the project belongs to the
 * app.
 * <p>
 * On iOS the result is a framework that the Xcode project of the app embeds. It is named like the image
 * (HelloFx.framework for HelloFx.dylib), and each SDK has a separate directory:
 * <pre>
 * iphoneos/&lt;Name&gt;.framework     &lt;Name&gt;, the image as @rpath/&lt;Name&gt;.framework/&lt;Name&gt;
 * (iphonesimulator/ for the      Headers/, the header of the image and every native/include/*.h
 * simulator)                     Modules/module.modulemap, the module of those headers
 *                                Info.plist
 * mobile/ios/Info.plist.sample   an app Info.plist with the keys of all ios/Partial-Info.plist,
 *                                and -Dmobile.app.languages as its localizations. The app copies it
 *                                once and edits the copy from then on
 * mobile/ios/&lt;Package&gt;/          the Swift packages of all ios/packages/, used by the Xcode project of the app
 * </pre>
 * If modules have files in ios/project/, the Xcode project of the app goes to ios/ in -Dmobile.bundle.dir. It has these
 * files and an Info.plist like the sample. Each ${mobile.&lt;name&gt;} in the files is replaced with the name, id,
 * label, main class, or minimum iOS version of the app, or with the path to the directory of the image. Only missing
 * files are written, because the project belongs to the app. Nothing is written to ios/ if it already has a different
 * .xcodeproj.
 * <p>
 * Gradle compiles the Dalvik sources of all jars together, with the libraries from the dependencies. The compileSdk is
 * the Gradle property compileSdk of the app, or else the newest platform in the SDK set by -Dmobile.android.sdk. Every
 * image build rewrites src/main/ in the module, but keeps the build/ directory of Gradle. MobileLinkFeature handles the
 * native sources.
 * <p>
 * Not API. Enabled with --features.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class MobilePackageFeature implements Feature {

    private static final String MOBILE = "META-INF/mobile/";
    private static final String DALVIK_SOURCES = "android/java/";
    private static final String DEPENDENCIES = "android/dependencies.txt";
    private static final Pattern COORDINATE = Pattern.compile("[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+:[A-Za-z0-9_.+-]+");
    private static final Pattern CLASS_NAME = Pattern.compile("\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*(\\.\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*)*");
    private static final String MANIFEST_PART = "android/manifest.xml";
    private static final Pattern MANIFEST = Pattern.compile("<manifest\\b([^>]*)>(.*)</manifest>", Pattern.DOTALL);
    private static final Pattern APPLICATION = Pattern.compile("<application\\b([^>]*)>(.*)</application>", Pattern.DOTALL);
    private static final Pattern QUERIES = Pattern.compile("<queries\\b([^>]*)>(.*?)</queries>", Pattern.DOTALL);
    private static final Pattern ANDROID_NAMESPACE = Pattern.compile("(\\s+xmlns:android=\"[^\"]*\")?\\s*");
    private static final Pattern XML_COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final String REQUEST_ACTIVITY = "us.hebi.mobile.platform.android.RequestActivity";
    private static final Pattern USES_PERMISSION = Pattern.compile("<uses-permission\\s([^>]*)>");
    private static final Pattern ATTRIBUTE = Pattern.compile("([A-Za-z0-9_:.-]+)\\s*=\\s*\"([^\"]*)\"");
    private static final Pattern USES_PERMISSION_ELEMENT = Pattern.compile("<uses-permission\\s[^>]*>(\\s*</uses-permission>)?");
    private static final Pattern INTENT_FILTER = Pattern.compile("[ \\t]*<intent-filter\\b.*?</intent-filter>[ \\t]*\\R?", Pattern.DOTALL);
    private static final Pattern PROPERTY = Pattern.compile("\\$\\{(mobile\\.[A-Za-z0-9_.]+)}");
    private static final String CALLBACK_SCHEME = "mobile.browser.callbackScheme";
    private static final Pattern SCHEME = Pattern.compile("[a-z][a-z0-9+.-]*");
    private static final String IOS_HEADERS = "native/include/";
    private static final String PARTIAL_INFO_PLIST = "ios/Partial-Info.plist";
    private static final String IOS_PACKAGES = "ios/packages/";
    private static final String IOS_PROJECT = "ios/project/";
    private static final Pattern GITIGNORE = Pattern.compile("(^|/)gitignore$");
    private static final Pattern PLATFORM = Pattern.compile("android-(\\d+)(?:\\.(\\d+))?");
    private static final Pattern NDK_COMPILER = Pattern.compile("-android(\\d+)-clang");
    private static final String PROJECT = "android-project/";
    private static final String GRADLE_WRAPPER = "gradle/wrapper/gradle-wrapper.properties";
    private static final Pattern GRADLE_VERSION = Pattern.compile("distributionUrl=.*gradle-(\\d+(?:\\.\\d+)*)-(?:bin|all)\\.zip");
    private static final Pattern AGP_VERSION = Pattern.compile("id\\(\"com\\.android\\.application\"\\)\\s+version\\s+\"(\\d+(?:\\.\\d+)*)\"");
    // The files of the app project that are the same for every app. They are resources below android-project/, where
    // .gitignore is stored as gitignore because Maven leaves .gitignore out of a jar.
    private static final List<String> PROJECT_FILES = List.of(".gitignore", "build.gradle.kts", "gradlew", "gradlew.bat",
            "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties", "app/build.gradle.kts",
            "app/src/main/AndroidManifest.xml");

    // The keys are the names of the class path entries. The values are the files below META-INF/mobile, the coordinates
    // in dependencies.txt, and the metadata file.
    private final Map<String, Map<String, byte[]>> sources = new LinkedHashMap<>();
    private final Map<String, List<String>> dependencies = new LinkedHashMap<>();
    private final Map<String, MobileMetadata> metadata = new LinkedHashMap<>();
    private static volatile MobileMetadataSelection selection;
    private int compileSdk;
    private Path bundle;

    @Override
    public boolean isInConfiguration(IsInConfigurationAccess access) {
        return Platform.includedIn(Platform.ANDROID.class) || Platform.includedIn(Platform.IOS.class);
    }

    @Override
    public void duringSetup(DuringSetupAccess access) {
        for (Path entry : access.getApplicationClassPath()) {
            readEntry(entry, sources, metadata, dependencies);
        }
        if (Platform.includedIn(Platform.ANDROID.class)) {
            try {
                compileSdk = findCompileSdk(System.getProperty("mobile.android.sdk"));
            } catch (IOException ioe) {
                throw new UncheckedIOException("Could not list the platforms of the Android SDK", ioe);
            }
            bundle = getBundleDirectory("Android", "android/");
        } else if (sources.values().stream().anyMatch(files -> files.keySet().stream().anyMatch(path -> path.startsWith(IOS_PROJECT)))) {
            bundle = getBundleDirectory("iOS", "ios/");
        }
    }

    // The path of the image doesn't tell where the directory of the app is, so the build has to set it
    private static Path getBundleDirectory(String os, String directory) {
        String bundleDirectory = System.getProperty("mobile.bundle.dir");
        if (bundleDirectory == null || bundleDirectory.isEmpty()) {
            throw new IllegalStateException("The " + os + " app project needs -Dmobile.bundle.dir=<the app's directory, such as"
                    + " ${project.basedir}> in the image's build arguments, it goes to its " + directory);
        }
        return Path.of(bundleDirectory).toAbsolutePath().normalize();
    }

    // The major API level of the newest platform in the SDK set by -Dmobile.android.sdk
    static int findCompileSdk(String sdk) throws IOException {
        Path platforms = Path.of(sdk == null ? "" : sdk, "platforms");
        if (sdk == null || !Files.isDirectory(platforms)) {
            throw new IllegalStateException("The compileSdk of the Android library needs -Dmobile.android.sdk=<an Android SDK>"
                    + " in the image's build arguments, instead of " + sdk);
        }
        try (Stream<Path> list = Files.list(platforms)) {
            return list.filter(platform -> parseApiLevel(platform) >= 0 && Files.isRegularFile(platform.resolve("android.jar")))
                    .mapToInt(MobilePackageFeature::parseApiLevel)
                    .max()
                    .orElseThrow(() -> new IllegalStateException("The Android SDK " + sdk + " has no platforms/android-<api>/android.jar")) / 1000;
        }
    }

    // android-36.1 as 36001, -1 for a preview or extension platform
    private static int parseApiLevel(Path platform) {
        Matcher api = PLATFORM.matcher(platform.getFileName().toString());
        return api.matches() ? Integer.parseInt(api.group(1)) * 1000 + (api.group(2) == null ? 0 : Integer.parseInt(api.group(2))) : -1;
    }

    // The builder runs one image per process. Null when no class path entry has a metadata file
    static MobileMetadataSelection getSelection() {
        return selection;
    }

    @Override
    public void afterAnalysis(AfterAnalysisAccess access) {
        if (metadata.isEmpty()) {
            return;
        }
        MobileMetadataSelection selected = select(sources, metadata, name -> access.findClassByName(name) != null,
                method -> findDeclaredMethods(access, method).findAny().isPresent(), name -> isUsed(access, access.findClassByName(name)),
                method -> findDeclaredMethods(access, method).anyMatch(access::isReachable));
        selected.describeIncludedEntries().forEach(entry -> System.out.println("MobilePackageFeature: includes " + entry));
        if (!selected.describeExcludedEntries().isEmpty()) {
            System.out.println("MobilePackageFeature: leaves out " + String.join(", ", selected.describeExcludedEntries()));
        }
        selection = selected;
    }

    // Selects the metadata entries of the class path, and removes the files of the excluded entries from sources
    static MobileMetadataSelection select(Map<String, Map<String, byte[]>> sources, Map<String, MobileMetadata> metadata,
                                          Predicate<String> classExists, Predicate<String> methodExists,
                                          Predicate<String> isTypeReached, Predicate<String> isMethodReached) {
        SequencedMap<String, MobileMetadataSelection.ClassPathEntry> classPath = new LinkedHashMap<>();
        sources.forEach((source, files) -> classPath.put(source, new MobileMetadataSelection.ClassPathEntry(metadata.get(source), Set.copyOf(files.keySet()))));
        MobileMetadataSelection selected = new MobileMetadataSelection(classPath, classExists, methodExists, isTypeReached, isMethodReached);
        sources.forEach((source, files) -> files.keySet().removeAll(selected.getExcludedFiles(source)));
        return selected;
    }

    @Override
    public void afterImageWrite(AfterImageWriteAccess access) {
        Path image = access.getImagePath().toAbsolutePath();
        try {
            if (selection != null) {
                write(image.resolveSibling("mobile").resolve("mobile-metadata-report.json"), selection.getReport().getBytes(StandardCharsets.UTF_8));
            }
            if (Platform.includedIn(Platform.ANDROID.class)) {
                writeAndroid(image, bundle.resolve("android"), sources, dependencies, selection,
                        (String) MobileLinkFeature.getOptionValue("Class"), compileSdk, getAndroidMinSdk());
            } else {
                writeIos(image);
            }
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not write what the host project of " + image + " needs", ioe);
        }
    }

    private static String getAndroidLibraryName(Path image) {
        return "lib" + toSnakeCase(getBaseName(image)) + ".so";
    }

    private static String getBaseName(Path image) {
        String fileName = image.getFileName().toString();
        return fileName.substring(0, fileName.lastIndexOf('.'));
    }

    // HelloFx to hello_fx, HTTPServer to http_server, Mp3Player to mp3_player, lowercase stays as is
    static String toSnakeCase(String name) {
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

    // The library module next to the image and the missing files of the app project
    static void writeAndroid(Path image, Path project, Map<String, Map<String, byte[]>> sources,
                             Map<String, List<String>> dependencies, MobileMetadataSelection selection, String mainClass,
                             int compileSdk, String minSdk) throws IOException {
        String baseName = getBaseName(image);
        String name = toSnakeCase(baseName);
        Path module = image.resolveSibling("android");

        Map<String, byte[]> javaSources = new TreeMap<>();
        sources.forEach((source, files) -> files.forEach((path, content) -> {
            if (path.startsWith(DALVIK_SOURCES) && path.endsWith(".java") && javaSources.put(path.substring(DALVIK_SOURCES.length()), content) != null) {
                throw new IllegalStateException("Two class path entries contain the Dalvik source " + path);
            }
        }));
        Map<String, String> permissions = new TreeMap<>();
        Map<String, String> queries = new TreeMap<>();
        Map<String, String> components = new TreeMap<>();
        collectManifestParts(sources, selection, permissions, queries, components);
        if (selection != null) {
            selection.getAndroidPermissions().forEach(permission -> addPermission(permissions, permission, ""));
        }

        // The module directory itself stays, since Gradle keeps build/ in it
        Path main = module.resolve("src").resolve("main");
        clear(main);
        for (Map.Entry<String, byte[]> source : javaSources.entrySet()) {
            write(main.resolve("java").resolve(source.getKey()), source.getValue());
        }
        Path jniLibs = Files.createDirectories(main.resolve("jniLibs").resolve("arm64-v8a"));
        Files.copy(image, jniLibs.resolve(getAndroidLibraryName(image)));
        Files.writeString(main.resolve("AndroidManifest.xml"), createAndroidManifest(name, mainClass, permissions, queries, components));
        Files.writeString(module.resolve("build.gradle.kts"), createBuildScript(name, compileSdk, minSdk, collectAndroidLibraries(sources.keySet(), dependencies, selection)));
        Files.writeString(module.resolve("consumer-rules.pro"), createKeepRules(javaSources.keySet()));

        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("settings.gradle.kts", createSettingsScript(baseName, computeRelativePath(project, module)).getBytes(StandardCharsets.UTF_8));
        // An app without a main class needs -Dmobile.app.id only for its first build
        if (!Files.exists(project.resolve("gradle.properties"))) {
            files.put("gradle.properties", createGradleProperties(getApplicationId(System.getProperty("mobile.app.id"), mainClass),
                    System.getProperty("mobile.app.label", baseName), minSdk, compileSdk).getBytes(StandardCharsets.UTF_8));
        }
        for (String file : PROJECT_FILES) {
            try (InputStream input = MobilePackageFeature.class.getResourceAsStream(PROJECT + file.replaceFirst("^\\.", ""))) {
                files.put(file, input.readAllBytes());
            }
        }
        findOlderVersions(project, files).forEach(notice -> System.out.println("MobilePackageFeature: " + notice));
        List<String> created = writeProject(project, files);
        if (!created.isEmpty()) {
            System.out.println("MobilePackageFeature: created " + String.join(", ", created) + " in " + project);
        }
    }

    // Writes the files that are missing in the app project (<mobile.bundle.dir>/android or ios), and returns their
    // names. From then on the files belong to the app.
    static List<String> writeProject(Path project, Map<String, byte[]> files) throws IOException {
        List<String> created = new ArrayList<>();
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            Path path = project.resolve(file.getKey());
            if (Files.exists(path)) {
                continue;
            }
            write(path, file.getValue());
            if (file.getKey().equals("gradlew") && Files.getFileStore(path).supportsFileAttributeView(PosixFileAttributeView.class)) {
                Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(path);
                permissions.addAll(Set.of(PosixFilePermission.OWNER_EXECUTE, PosixFilePermission.GROUP_EXECUTE, PosixFilePermission.OTHERS_EXECUTE));
                Files.setPosixFilePermissions(path, permissions);
            }
            created.add(file.getKey());
        }
        return created;
    }

    // A notice for each project file with an older Gradle or Android Gradle Plugin than the generator writes. Files
    // whose version can't be parsed are skipped.
    static List<String> findOlderVersions(Path project, Map<String, byte[]> files) throws IOException {
        List<String> notices = new ArrayList<>();
        findOlderVersion(project, files, GRADLE_WRAPPER, GRADLE_VERSION, "Gradle").ifPresent(notices::add);
        findOlderVersion(project, files, "build.gradle.kts", AGP_VERSION, "AGP").ifPresent(notices::add);
        return notices;
    }

    private static Optional<String> findOlderVersion(Path project, Map<String, byte[]> files, String file, Pattern version, String tool) throws IOException {
        Path path = project.resolve(file);
        if (!Files.isRegularFile(path) || !files.containsKey(file)) {
            return Optional.empty();
        }
        Matcher used = version.matcher(Files.readString(path));
        Matcher generated = version.matcher(new String(files.get(file), StandardCharsets.UTF_8));
        if (!used.find() || !generated.find() || compareVersions(used.group(1), generated.group(1)) >= 0) {
            return Optional.empty();
        }
        return Optional.of(project.getFileName() + "/" + file + " uses " + tool + " " + used.group(1) + ", the generator writes "
                + generated.group(1) + "; delete the file to get the current default");
    }

    // Compares the parts as numbers, so 9.8.1 is older than 9.10. A missing part counts as 0.
    private static int compareVersions(String a, String b) {
        String[] left = a.split("\\.");
        String[] right = b.split("\\.");
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            int compared = Integer.compare(i < left.length ? Integer.parseInt(left[i]) : 0, i < right.length ? Integer.parseInt(right[i]) : 0);
            if (compared != 0) {
                return compared;
            }
        }
        return 0;
    }

    // The path from the app project to the library module, with forward slashes for the Gradle script
    static String computeRelativePath(Path project, Path module) {
        return project.normalize().relativize(module.normalize()).toString().replace('\\', '/');
    }

    // -Dmobile.app.id, else the package of the main class
    static String getApplicationId(String appId, String mainClass) {
        if (appId != null && !appId.isEmpty()) {
            return appId;
        }
        int dot = mainClass == null ? -1 : mainClass.lastIndexOf('.');
        if (dot < 0) {
            throw new IllegalStateException("The id of the app needs -Dmobile.app.id=<id> in the image's"
                    + " build arguments, or a main class in a package, instead of " + mainClass);
        }
        return mainClass.substring(0, dot);
    }

    static String createSettingsScript(String name, String module) {
        return """
                pluginManagement {
                    repositories {
                        google()
                        mavenCentral()
                        gradlePluginPortal()
                    }
                }
                dependencyResolutionManagement {
                    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                    repositories {
                        google()
                        mavenCentral()
                    }
                }
                rootProject.name = "%s"
                include(":app")
                // The library module that the Android image build writes next to the image. It has the image, and the Android sources
                // and permissions of the modules.
                include(":mobile")
                project(":mobile").projectDir = file("%s")
                """.formatted(name, module);
    }

    // The properties that app/build.gradle.kts and the manifest read. They can be overridden with -P, without a new
    // image build.
    static String createGradleProperties(String applicationId, String label, String minSdk, int compileSdk) {
        return """
                # The application id, which is also the namespace of the app project
                applicationId=%s
                # The name under the launcher icon
                label=%s
                # The lowest Android API level, at least the one the image is built for (android.api)
                minSdk=%s
                # The Android API level that the app and the generated library module :mobile compile against
                compileSdk=%d
                # The API level the app targets, which Google Play raises every year
                targetSdk=%d
                # The app and :mobile compile at Java 8, because Gradle on GraalVM can't build the JDK image for a higher level
                android.javaCompile.suppressSourceTargetDeprecationWarning=true
                """.formatted(escapePropertyValue(applicationId), escapePropertyValue(label), minSdk, compileSdk, compileSdk);
    }

    // Gradle reads the file as ISO 8859-1
    private static String escapePropertyValue(String value) {
        StringBuilder escaped = new StringBuilder();
        for (char c : value.toCharArray()) {
            if (c == '\\') {
                escaped.append("\\\\");
            } else if (c < 0x20 || c > 0x7e) {
                escaped.append("\\u%04x".formatted((int) c));
            } else {
                escaped.append(c);
            }
        }
        return escaped.toString();
    }

    // The Android libraries are grouped by the class path entry that lists them, in the order of the class path. Each
    // coordinate is written once. If there are two versions of a library, Gradle picks the higher one.
    static String createBuildScript(String name, int compileSdk, String minSdk, Map<String, List<String>> dependencies) {
        StringBuilder script = new StringBuilder("""
                // Generated by MobilePackageFeature, every image build rewrites it
                plugins {
                    id("com.android.library")
                }

                android {
                    namespace = "us.hebi.mobile.image.%s"
                    compileSdk = providers.gradleProperty("compileSdk").map(String::toInt).getOrElse(%d)

                    defaultConfig {
                        minSdk = %s
                        consumerProguardFiles("consumer-rules.pro")
                    }

                    compileOptions {
                        sourceCompatibility = JavaVersion.VERSION_1_8
                        targetCompatibility = JavaVersion.VERSION_1_8
                    }
                }

                // Without javac's warning that Java 8 is obsolete
                tasks.withType<JavaCompile>().configureEach {
                    options.compilerArgs.add("-Xlint:-options")
                }
                """.formatted(name.replaceAll("[^A-Za-z0-9_]", "_"), compileSdk, minSdk));
        Set<String> written = new TreeSet<>();
        StringBuilder block = new StringBuilder();
        dependencies.forEach((source, coordinates) -> {
            List<String> added = coordinates.stream().filter(written::add).toList();
            if (!added.isEmpty()) {
                block.append(block.isEmpty() ? "" : "\n").append("    // ").append(source).append('\n');
                added.forEach(coordinate -> block.append("    implementation(\"").append(coordinate).append("\")\n"));
            }
        });
        if (!block.isEmpty()) {
            script.append("\ndependencies {\n").append(block).append("}\n");
        }
        return script.toString();
    }

    // The coordinates for each class path entry, in the order of the class path. The ones from dependencies.txt come
    // first, then the ones from the included metadata entries.
    static Map<String, List<String>> collectAndroidLibraries(Collection<String> sources, Map<String, List<String>> dependencies,
                                                      MobileMetadataSelection selection) {
        if (selection == null) {
            return dependencies;
        }
        Map<String, List<String>> libraries = new LinkedHashMap<>();
        for (String source : sources) {
            List<String> coordinates = new ArrayList<>(dependencies.getOrDefault(source, List.of()));
            for (MobileMetadata.Entry entry : selection.getIncludedEntries(source)) {
                for (String coordinate : entry.android.dependencies) {
                    if (!COORDINATE.matcher(coordinate).matches()) {
                        throw new IllegalStateException(source + "!" + MOBILE + MobileMetadata.FILE + ": entry " + entry.name
                                + " has no group:artifact:version but " + coordinate);
                    }
                    coordinates.add(coordinate);
                }
            }
            if (!coordinates.isEmpty()) {
                libraries.put(source, coordinates);
            }
        }
        return libraries;
    }

    // The group:artifact:version lines of a dependencies.txt, without blank lines and # comments
    static List<String> parseDependencies(String file, String content) {
        List<String> coordinates = new ArrayList<>();
        List<String> lines = content.lines().toList();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (!COORDINATE.matcher(line).matches()) {
                throw new IllegalStateException(file + ":" + (i + 1) + " is no group:artifact:version but " + line);
            }
            coordinates.add(line);
        }
        return coordinates;
    }

    // Collects the permissions by name, and the children of <queries> and <application> by module. The module is the
    // class path entry for android/manifest.xml, and source/entry for the manifest of an included metadata entry.
    static void collectManifestParts(Map<String, Map<String, byte[]>> sources, MobileMetadataSelection selection, Map<String, String> permissions,
                              Map<String, String> queries, Map<String, String> components) {
        sources.forEach((source, files) -> {
            collectManifestPart(source, source + "!" + MOBILE + MANIFEST_PART, files.get(MANIFEST_PART), permissions, queries, components);
            if (selection != null) {
                for (MobileMetadata.Entry entry : selection.getIncludedEntries(source)) {
                    if (entry.android.manifest != null) {
                        collectManifestPart(source + "/" + entry.name, source + "!" + MOBILE + entry.android.manifest, files.get(entry.android.manifest),
                                permissions, queries, components);
                    }
                }
            }
        });
    }

    private static void collectManifestPart(String module, String file, byte[] part, Map<String, String> permissions, Map<String, String> queries,
                                     Map<String, String> components) {
        if (part == null) {
            return;
        }
        String manifest = fillProperties(file, extractManifestChildren(file, new String(part, StandardCharsets.UTF_8)), System::getProperty);
        parsePermissions(manifest).forEach((permission, attributes) -> addPermission(permissions, permission, attributes));
        String visible = extractQueries(file, manifest);
        if (!visible.isEmpty()) {
            queries.put(module, visible);
        }
        String children = extractApplicationChildren(file, manifest);
        if (!children.isEmpty()) {
            components.put(module, children);
        }
    }

    // permissions has the other attributes of each permission. queries and components have the children that each
    // module adds to <queries> and <application>. Everything is written in the order of the maps, which the caller
    // sorts by name. mainClass is the value of -H:Class, or null without one.
    static String createAndroidManifest(String name, String mainClass, Map<String, String> permissions, Map<String, String> queries,
                                  Map<String, String> components) {
        StringBuilder manifest = new StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
                .append("<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">\n");
        permissions.forEach((permission, attributes) -> manifest.append("    <uses-permission android:name=\"").append(permission)
                .append('"').append(attributes).append(" />\n"));
        if (!queries.isEmpty()) {
            manifest.append("    <queries>\n");
            appendModules(manifest, queries);
            manifest.append("    </queries>\n");
        }
        manifest.append("    <application>\n        <meta-data android:name=\"us.hebi.mobile.library\" android:value=\"")
                .append(name).append("\" />\n");
        if (mainClass != null && !mainClass.isEmpty()) {
            manifest.append("        <meta-data android:name=\"us.hebi.mobile.main\" android:value=\"").append(mainClass).append("\" />\n");
        }
        manifest
                // Translucent, because the system dialog or the activity that it starts is shown on top of the app
                .append("        <activity android:name=\"").append(REQUEST_ACTIVITY)
                .append("\" android:theme=\"@android:style/Theme.Translucent.NoTitleBar\" android:exported=\"false\" />\n");
        appendModules(manifest, components);
        return manifest.append("    </application>\n</manifest>\n").toString();
    }

    // Adds the children of each module below a comment with the name of the module, indented into the element
    private static void appendModules(StringBuilder manifest, Map<String, String> modules) {
        modules.forEach((module, children) -> {
            manifest.append("        <!-- ").append(module).append(" -->\n");
            children.lines().forEach(line -> manifest.append(line.isBlank() ? "" : "        " + line).append('\n'));
        });
    }

    // The content of <manifest> in the android/manifest.xml of a module, without comments
    static String extractManifestChildren(String file, String content) {
        Matcher manifest = MANIFEST.matcher(XML_COMMENT.matcher(content).replaceAll(""));
        if (!manifest.find()) {
            throw new IllegalStateException(file + " has no <manifest> ... </manifest> around the permissions and the <application>"
                    + " the module adds to the app's");
        }
        if (!ANDROID_NAMESPACE.matcher(manifest.group(1)).matches()) {
            throw new IllegalStateException(file + " has more than xmlns:android on <manifest>, whose attributes are the app's:"
                    + manifest.group(1));
        }
        String other = APPLICATION.matcher(QUERIES.matcher(USES_PERMISSION_ELEMENT.matcher(manifest.group(2)).replaceAll(""))
                .replaceAll("")).replaceAll("").strip();
        if (!other.isEmpty()) {
            throw new IllegalStateException(file + " has more than uses-permission, queries and application in <manifest>,"
                    + " which the app's manifest would not carry: " + other);
        }
        return manifest.group(2);
    }

    // Replaces each ${mobile.<name>} with the property of that name from the image build. An empty property counts as
    // unset, and an <intent-filter> with an unset property is removed. ${applicationId} stays for the build of the app.
    static String fillProperties(String file, String manifest, Function<String, String> properties) {
        Function<String, String> set = name -> Optional.ofNullable(properties.apply(name)).filter(value -> !value.isEmpty()).orElse(null);
        String filters = INTENT_FILTER.matcher(manifest).replaceAll(filter -> PROPERTY.matcher(filter.group()).results()
                .allMatch(property -> set.apply(property.group(1)) != null) ? Matcher.quoteReplacement(filter.group()) : "");
        return PROPERTY.matcher(filters).replaceAll(property -> {
            String name = property.group(1);
            String value = set.apply(name);
            if (value == null) {
                throw new IllegalStateException(file + " needs -D" + name + "=<value> in the image's build arguments");
            }
            // This check is only for MobileBrowser. If a second module needs a check, the checks belong in the modules.
            if (name.equals(CALLBACK_SCHEME) && (!SCHEME.matcher(value).matches()
                    || value.equalsIgnoreCase("http") || value.equalsIgnoreCase("https"))) {
                throw new IllegalStateException("-D" + CALLBACK_SCHEME + " is the bare lower-case scheme of the app's redirect,"
                        + " such as com.example.app for com.example.app://callback, and neither http nor https, instead of " + value
                        + ". Android matches the scheme by case and browsers send it in lower case");
            }
            return Matcher.quoteReplacement(value);
        });
    }

    // The permissions of a manifest with their other android: attributes, such as android:maxSdkVersion. The attributes
    // are sorted by name and each one starts with a space, or the text is "" without any. Attributes such as tools: are
    // left out, because they only belong in the manifest of the app.
    static Map<String, String> parsePermissions(String manifest) {
        Map<String, String> permissions = new TreeMap<>();
        Matcher permission = USES_PERMISSION.matcher(manifest);
        while (permission.find()) {
            Map<String, String> attributes = new TreeMap<>();
            Matcher attribute = ATTRIBUTE.matcher(permission.group(1));
            while (attribute.find()) {
                if (attribute.group(1).startsWith("android:")) {
                    attributes.put(attribute.group(1), attribute.group(2));
                }
            }
            String name = attributes.remove("android:name");
            if (name != null) {
                StringBuilder others = new StringBuilder();
                attributes.forEach((key, value) -> others.append(' ').append(key).append("=\"").append(value).append('"'));
                permissions.put(name, others.toString());
            }
        }
        return permissions;
    }

    // If two modules declare a permission differently, it gets no attributes. Otherwise the maxSdkVersion or
    // usesPermissionFlags of one module would also restrict the permission for the other module.
    static void addPermission(Map<String, String> permissions, String name, String attributes) {
        permissions.merge(name, attributes, (one, other) -> {
            if (one.equals(other)) {
                return one;
            }
            System.out.println("MobilePackageFeature: modules declare " + name + " differently, as" + (one.isEmpty() ? " plain" : one)
                    + " and" + (other.isEmpty() ? " plain" : other) + ", so it goes into the manifest without attributes");
            return "";
        });
    }

    // The content of <application> in the manifest of a module, or "" without one. ${applicationId} stays for the build
    // of the app.
    static String extractApplicationChildren(String file, String manifest) {
        Matcher application = APPLICATION.matcher(manifest);
        if (!application.find()) {
            return "";
        }
        // The generated manifest declares the android namespace and no other
        if (!ANDROID_NAMESPACE.matcher(application.group(1)).matches()) {
            throw new IllegalStateException(file + " has more than xmlns:android on <application>, whose attributes are the app's:"
                    + application.group(1));
        }
        // stripIndent counts the line of the closing tag even when it is blank
        return application.group(2).stripTrailing().stripIndent().strip();
    }

    // The content of all <queries> blocks in the manifest of a module, or "" without any. They list the other apps that
    // the module needs to see.
    static String extractQueries(String file, String manifest) {
        StringBuilder children = new StringBuilder();
        Matcher queries = QUERIES.matcher(manifest);
        while (queries.find()) {
            if (!ANDROID_NAMESPACE.matcher(queries.group(1)).matches()) {
                throw new IllegalStateException(file + " has more than xmlns:android on <queries>, which has no attributes:"
                        + queries.group(1));
            }
            String block = queries.group(2).stripTrailing().stripIndent().strip();
            if (!block.isEmpty()) {
                children.append(children.isEmpty() ? "" : "\n").append(block);
            }
        }
        return children.toString();
    }

    // Native code finds these classes and their members by name. R8 can't see this. A source file only has one
    // top-level class, so the path gives the name of the class.
    static String createKeepRules(Set<String> sourcePaths) {
        StringBuilder rules = new StringBuilder();
        for (String path : sourcePaths) {
            String name = path.substring(0, path.length() - ".java".length()).replace('/', '.');
            if (!CLASS_NAME.matcher(name).matches()) {
                throw new IllegalStateException("The path of the Dalvik source " + MOBILE + DALVIK_SOURCES + path + " is no class name");
            }
            rules.append("-keep class ").append(name).append(" { *; }\n");
            rules.append("-keep class ").append(name).append("$* { *; }\n");
        }
        return rules.toString();
    }

    // The API level of the NDK compiler the image is linked with, e.g. 29 of aarch64-linux-android29-clang
    private static String getAndroidMinSdk() {
        Object compiler = MobileLinkFeature.getOptionValue("CCompilerPath");
        Matcher level = compiler == null ? null : NDK_COMPILER.matcher(Path.of(compiler.toString()).getFileName().toString());
        if (level == null || !level.find()) {
            throw new IllegalStateException("The Android library takes its minSdk from -H:CCompilerPath, which has to be an"
                    + " NDK compiler such as aarch64-linux-android29-clang, not " + compiler);
        }
        return level.group(1);
    }

    private void writeIos(Path image) throws IOException {
        String fileName = image.getFileName().toString();
        String name = getBaseName(image);
        boolean simulator = MobileLinkFeature.getOsDirectory().equals("ios-simulator");
        Path target = image.getParent();

        Path framework = target.resolve(simulator ? "iphonesimulator" : "iphoneos").resolve(name + ".framework");
        clear(framework);
        Path binary = framework.resolve(name);
        Files.copy(image, binary);
        // Apps find the library as the binary of the framework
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
        Files.writeString(framework.resolve("Info.plist"), createFrameworkPlist(name, simulator ? "iPhoneSimulator" : "iPhoneOS"));

        Map<String, byte[]> fragments = new TreeMap<>();
        sources.forEach((source, files) -> {
            if (files.containsKey(PARTIAL_INFO_PLIST)) {
                fragments.put(source, files.get(PARTIAL_INFO_PLIST));
            }
            if (selection != null) {
                for (MobileMetadata.Entry entry : selection.getIncludedEntries(source)) {
                    if (entry.ios.plist != null) {
                        fragments.put(source + "/" + entry.name, files.get(entry.ios.plist));
                    }
                }
            }
        });
        Map<String, byte[]> plists = new LinkedHashMap<>(fragments);
        if (selection != null) {
            plists.put(MobileMetadata.FILE, createUsagePlist(selection.getIosUsageDescriptions()));
        }
        Path directory = target.resolve("mobile").resolve("ios");
        clear(directory);
        String sample = createInfoPlist(fileName, System.getProperty("mobile.app.languages", ""), plists);
        Files.writeString(directory.resolve("Info.plist.sample"), sample);
        for (Map.Entry<String, byte[]> file : collectIosPackages(sources).entrySet()) {
            write(directory.resolve(file.getKey()), file.getValue());
        }

        Path project = bundle == null ? null : bundle.resolve("ios");
        Map<String, byte[]> files = new LinkedHashMap<>(collectIosProject(sources, property -> switch (property) {
            case "mobile.app.name" -> name;
            case "mobile.app.id" -> getApplicationId(System.getProperty("mobile.app.id"), (String) MobileLinkFeature.getOptionValue("Class"));
            case "mobile.app.label" -> System.getProperty("mobile.app.label", name);
            case "mobile.app.main" -> (String) MobileLinkFeature.getOptionValue("Class");
            case "mobile.ios.min" -> MobileLinkFeature.getIosMinimumVersion();
            case "mobile.target" -> computeRelativePath(project, target);
            default -> null;
        }));
        Path appPlist = project == null ? null : project.resolve("Info.plist");
        if (selection != null && appPlist != null && Files.exists(appPlist)) {
            Set<String> keys = readPlistKeys(appPlist.toString(), Files.readAllBytes(appPlist));
            selection.getIosUsageEntries().forEach((key, entry) -> {
                if (!keys.contains(key)) {
                    System.out.println("MobilePackageFeature: ios/Info.plist lacks " + key + ", which " + entry + " needs");
                }
            });
        }
        // Either no module has project files, or the app has a different Xcode project in ios/
        if (files.isEmpty() || hasOtherProject(project, files)) {
            return;
        }
        files.putIfAbsent("Info.plist", createAppInfoPlist(sample).getBytes(StandardCharsets.UTF_8));
        List<String> created = writeProject(project, files);
        if (!created.isEmpty()) {
            System.out.println("MobilePackageFeature: created " + String.join(", ", created) + " in " + project);
        }
    }

    // Whether the ios/ directory of the app has an .xcodeproj that is not in the project files of the modules
    static boolean hasOtherProject(Path project, Map<String, byte[]> files) throws IOException {
        if (!Files.isDirectory(project)) {
            return false;
        }
        Set<String> written = new TreeSet<>();
        files.keySet().forEach(file -> written.add(file.split("/", 2)[0]));
        try (Stream<Path> entries = Files.list(project)) {
            return entries.anyMatch(entry -> Files.isDirectory(entry) && entry.getFileName().toString().endsWith(".xcodeproj")
                    && !written.contains(entry.getFileName().toString()));
        }
    }

    // The files of the Swift packages in the modules, by their path relative to ios/packages/
    static Map<String, byte[]> collectIosPackages(Map<String, Map<String, byte[]>> sources) {
        Map<String, byte[]> packages = new TreeMap<>();
        sources.forEach((source, files) -> files.forEach((path, content) -> {
            if (!path.startsWith(IOS_PACKAGES)) {
                return;
            }
            if (path.indexOf('/', IOS_PACKAGES.length()) < 0) {
                throw new IllegalStateException(source + "!" + MOBILE + path + " is in no package directory of " + MOBILE + IOS_PACKAGES);
            }
            if (packages.put(path.substring(IOS_PACKAGES.length()), content) != null) {
                throw new IllegalStateException("Two class path entries contain the Swift package file " + path);
            }
        }));
        return packages;
    }

    // The files for the Xcode project of the app, by their path relative to ios/project/. gitignore is renamed to
    // .gitignore, and ${mobile.<name>} is replaced in text files.
    static Map<String, byte[]> collectIosProject(Map<String, Map<String, byte[]>> sources, Function<String, String> properties) {
        Map<String, byte[]> project = new TreeMap<>();
        sources.forEach((source, files) -> files.forEach((path, content) -> {
            if (!path.startsWith(IOS_PROJECT)) {
                return;
            }
            String name = GITIGNORE.matcher(path.substring(IOS_PROJECT.length())).replaceAll("$1.gitignore");
            String text;
            try {
                text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
            } catch (CharacterCodingException binary) {
                text = null;
            }
            byte[] filled = text == null ? content : fillProjectProperties(source + "!" + MOBILE + path, text, properties)
                    .getBytes(StandardCharsets.UTF_8);
            if (project.put(name, filled) != null) {
                throw new IllegalStateException("Two class path entries contain the Xcode project file " + path);
            }
        }));
        return project;
    }

    // Replaces each ${mobile.<name>} in a project file with the value from the image build
    static String fillProjectProperties(String file, String content, Function<String, String> properties) {
        return PROPERTY.matcher(content).replaceAll(property -> {
            String value = properties.apply(property.group(1));
            if (value == null || value.isEmpty()) {
                throw new IllegalStateException(file + " asks for ${" + property.group(1) + "}, which the image build has no value for");
            }
            if (value.contains("\"") || value.contains("\\")) {
                throw new IllegalStateException("${" + property.group(1) + "} of " + file + " is " + value + ", which must not contain \" or \\");
            }
            return Matcher.quoteReplacement(value);
        });
    }

    // The sample with a different comment, for the Info.plist of the app
    static String createAppInfoPlist(String sample) {
        return XML_COMMENT.matcher(sample).replaceFirst(Matcher.quoteReplacement("""
                <!-- The image build wrote this file once with the keys that the modules ask for. Now it belongs to the app, including
                     the wording of the usage descriptions. target/mobile/ios/Info.plist.sample shows what a later build asks for. -->"""));
    }

    private static String createFrameworkPlist(String name, String platform) {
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
                """.formatted(name, platform, MobileLinkFeature.getIosMinimumVersion());
    }

    // Merges the top-level keys of the fragments, such as the Partial-Info.plist files of the modules. If several have
    // the same key, the last one in the order of the map wins. The caller sorts the files by the name of the class path
    // entry. This is only a sample of what the modules ask for, because the Info.plist belongs to the app. The declared
    // languages go first as CFBundleLocalizations. Without them iOS treats the app as English only.
    static String createInfoPlist(String image, String languages, Map<String, byte[]> fragments) {
        Map<String, Element> entries = new LinkedHashMap<>();
        fragments.forEach((source, fragment) -> {
            Element dict = findTopDict(source + "!" + MOBILE + PARTIAL_INFO_PLIST, fragment);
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
                <!-- A sample for the app that hosts %s. Copy it into the Xcode project once as the
                     Info.plist of the target (INFOPLIST_FILE). From then on you edit the copy, including the wording of
                     the usage descriptions. Xcode merges it with the keys that the build settings generate. -->
                <plist version="1.0">
                <dict>
                """.formatted(image));
        List<Locale> localizations = AppLanguages.parseTags(languages);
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

    // Checks the methods and constructors instead of the class. GraalVM marks the enclosing class of every reachable
    // nested type as reachable, together with the static fields of that class.
    private static boolean isUsed(AfterAnalysisAccess access, Class<?> type) {
        return Stream.of(type.getDeclaredMethods()).anyMatch(access::isReachable)
                || Stream.of(type.getDeclaredConstructors()).anyMatch(access::isReachable);
    }

    // Every overload of a "fully.qualified.Class#methodName", none for an unknown class
    private static Stream<Method> findDeclaredMethods(AfterAnalysisAccess access, String method) {
        int hash = method.indexOf('#');
        Class<?> type = hash < 0 ? null : access.findClassByName(method.substring(0, hash));
        return type == null ? Stream.empty() : Stream.of(type.getDeclaredMethods()).filter(declared -> declared.getName().equals(method.substring(hash + 1)));
    }

    // The usage descriptions of the included metadata entries as a fragment like a Partial-Info.plist
    static byte[] createUsagePlist(Map<String, String> usageDescriptions) {
        StringBuilder plist = new StringBuilder("<plist version=\"1.0\">\n<dict>\n");
        usageDescriptions.forEach((key, text) -> plist.append("    <key>").append(escape(key)).append("</key>\n    <string>")
                .append(escape(text)).append("</string>\n"));
        return plist.append("</dict>\n</plist>\n").toString().getBytes(StandardCharsets.UTF_8);
    }

    // The top-level keys of a property list
    static Set<String> readPlistKeys(String file, byte[] plist) {
        Set<String> keys = new TreeSet<>();
        for (Node node = findTopDict(file, plist).getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element key && key.getTagName().equals("key")) {
                keys.add(key.getTextContent().strip());
            }
        }
        return keys;
    }

    private static Element findTopDict(String file, byte[] fragment) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            // the DOCTYPE refers to Apple's DTD, which needs no download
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

    static void readEntry(Path classPathEntry, Map<String, Map<String, byte[]>> sources, Map<String, MobileMetadata> metadata,
                     Map<String, List<String>> dependencies) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try {
            if (Files.isDirectory(classPathEntry)) {
                for (String name : listNames(classPathEntry)) {
                    if (name.startsWith(MOBILE)) {
                        files.put(name.substring(MOBILE.length()), Files.readAllBytes(classPathEntry.resolve(name)));
                    }
                }
            } else if (Files.isRegularFile(classPathEntry)) {
                try (ZipFile jar = new ZipFile(classPathEntry.toFile())) {
                    for (ZipEntry entry : jar.stream().filter(entry -> !entry.isDirectory()).toList()) {
                        if (entry.getName().startsWith(MOBILE)) {
                            try (InputStream input = jar.getInputStream(entry)) {
                                files.put(entry.getName().substring(MOBILE.length()), input.readAllBytes());
                            }
                        }
                    }
                }
            }
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not read " + classPathEntry, ioe);
        }
        if (!files.isEmpty()) {
            String source = getSourceName(classPathEntry);
            sources.put(source, files);
            byte[] json = files.remove(MobileMetadata.FILE);
            if (json != null) {
                metadata.put(source, MobileMetadata.parse(source + "!" + MOBILE + MobileMetadata.FILE, json));
            }
            if (files.containsKey(DEPENDENCIES)) {
                dependencies.put(source, parseDependencies(source + "!" + MOBILE + DEPENDENCIES, new String(files.get(DEPENDENCIES), StandardCharsets.UTF_8)));
            }
        }
    }

    // Every file of a class path entry, as a resource name
    private static List<String> listNames(Path classPathEntry) {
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

    // The name of the jar, or of the module directory for class directories: target/classes in a reactor build, and
    // build/classes/java/main or build/resources/main in a Gradle build
    static String getSourceName(Path classPathEntry) {
        Path path = classPathEntry.toAbsolutePath();
        String name = path.getFileName().toString();
        if (name.endsWith(".jar")) {
            return name.substring(0, name.length() - ".jar".length());
        }
        for (Path build = path.getParent(); build != null && build.getParent() != null; build = build.getParent()) {
            if (build.getFileName().toString().equals("build")
                    && (path.startsWith(build.resolve("classes")) || path.startsWith(build.resolve("resources")))) {
                return build.getParent().getFileName().toString();
            }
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
