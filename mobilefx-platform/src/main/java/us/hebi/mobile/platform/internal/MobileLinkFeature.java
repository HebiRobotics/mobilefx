package us.hebi.mobile.platform.internal;

import com.oracle.svm.core.SubstrateOptions;
import com.oracle.svm.core.util.UserError;
import com.oracle.svm.hosted.FeatureImpl.BeforeImageWriteAccessImpl;
import com.oracle.svm.hosted.c.NativeLibraries;
import org.graalvm.nativeimage.ImageSingletons;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.hosted.Feature;
import org.graalvm.nativeimage.hosted.RuntimeClassInitialization;
import org.graalvm.nativeimage.hosted.RuntimeReflection;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Compiles the native sources of every class path entry and links them into the shared library that native-image builds
 * for Android or iOS. Activated with --features=us.hebi.mobile.platform.internal.MobileLinkFeature, so builds of the
 * same jars for other targets do not see it. Not API.
 * <p>
 * An entry can contain the following files:
 * <ul>
 * <li>META-INF/mobile/native/{common,&lt;os&gt;}/*.{c,m} are sources. They become one archive per entry, built with the
 * compiler and target of the image. The include path has the include directory of every entry and the common directory
 * of the entry itself.
 * <li>META-INF/mobile/native/&lt;os&gt;/lib*.a are prebuilt archives, with ios-simulator separate from ios. They are
 * resolved lazily, so only the objects that the image references are included. Symbols that only the host uses (Java_*
 * through ART) are not kept that way and belong in the sources.
 * <li>META-INF/mobile/cap/&lt;os&gt;/*.cap are the query results for the @CContexts of the entry, whose query programs
 * cannot run on the build machine. They are copied next to the ones of jdk-mobile-libs in -H:CAPCacheDir.
 * </ul>
 * The image calls into the sources through @CFunction, and the JNI functions are for ART on Android. An archive
 * contains the sources that the selection keeps. It is linked whole, since the host calls into it as well (JNI
 * functions, Objective-C classes). The JNI symbols are exported, and so are the functions that the metadata entries
 * export for a host.
 * <p>
 * The main class of the image and its main method are registered for a host that runs it by name, and
 * MobileLoggerFinder becomes the System.LoggerFinder of the image.
 * <p>
 * An Android image always links libandroid, so the natives of a module can use it without JavaFX. iOS frameworks need
 * no list, since -fmodules records them in the objects.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class MobileLinkFeature implements Feature {

    private static final String NATIVE = "META-INF/mobile/native/";
    private static final String CAP = "META-INF/mobile/cap/";
    private static final Pattern IOS_TARGET = Pattern.compile("-ios(\\d+(?:\\.\\d+)?)");
    private static volatile String iosMinimum;

    // Both by class path entry name: the archive, and the native sources with their objects. The sources are paths
    // below META-INF/mobile/.
    private final Map<String, Path> archives = new LinkedHashMap<>();
    private final Map<String, Map<String, Path>> archiveObjects = new LinkedHashMap<>();
    private final List<Path> prebuiltArchives = new ArrayList<>();

    @Override
    public boolean isInConfiguration(IsInConfigurationAccess access) {
        return Platform.includedIn(Platform.ANDROID.class) || Platform.includedIn(Platform.IOS.class);
    }

    // NativeLibraries reads the cache right after this callback
    @Override
    public void afterRegistration(AfterRegistrationAccess access) {
        if (!(Boolean) getCapOptionValue("UseCAPCache")) {
            return;
        }
        Path cache = Path.of((String) getCapOptionValue("CAPCacheDir")).toAbsolutePath();
        String prefix = CAP + getOsDirectory() + "/";
        for (Path entry : access.getApplicationClassPath()) {
            copyCapFiles(entry, prefix, cache);
        }
    }

    @Override
    public void duringSetup(DuringSetupAccess access) {
        Path directory = ImageSingletons.lookup(NativeLibraries.class).tempDirectory.resolve("natives");
        Map<String, Path> natives = new LinkedHashMap<>();
        for (Path entry : access.getApplicationClassPath()) {
            Path sources = findNativeSources(entry, directory);
            if (sources != null && natives.put(MobilePackageFeature.getSourceName(entry), sources) != null) {
                throw UserError.abort("Two class path entries with native sources are named %s", MobilePackageFeature.getSourceName(entry));
            }
        }
        if (natives.isEmpty()) {
            return;
        }
        String os = getOsDirectory();
        natives.values().forEach(sources -> prebuiltArchives.addAll(findPrebuiltArchives(sources, os)));
        List<String> compiler = createCompilerCommand();
        natives.values().stream().map(sources -> sources.resolve("include")).filter(Files::isDirectory)
                .forEach(include -> compiler.add("-I" + include));
        String target = Platform.includedIn(Platform.ANDROID.class) ? "android" : "ios";
        natives.forEach((name, sources) -> compile(name, sources, target, compiler, directory.resolve(name)));
    }

    // The host passes the name of the main class, and the launcher in mobilefx-host finds and runs the main method of
    // that class by reflection
    @Override
    public void beforeAnalysis(BeforeAnalysisAccess access) {
        installLoggerFinder(access);
        String name = (String) getOptionValue("Class");
        if (name.isEmpty()) {
            return;
        }
        Class<?> mainClass = access.findClassByName(name);
        try {
            RuntimeReflection.register(mainClass);
            RuntimeReflection.register(mainClass.getMethod("main", String[].class));
        } catch (NoSuchMethodException e) {
            throw UserError.abort("The main class " + name + " has no public static void main(String[])");
        }
    }

    // Not through ServiceLoader, since the JDK caches the finder in classes that are initialized at image build time.
    // That would bring the finder of the builder along
    private static void installLoggerFinder(BeforeAnalysisAccess access) {
        RuntimeClassInitialization.initializeAtBuildTime(MobileLoggerFinder.class);
        MobileLoggerFinder finder = new MobileLoggerFinder();
        access.registerFieldValueTransformer(getDeclaredField(System.LoggerFinder.class, "service"), (receiver, value) -> finder);
        access.registerFieldValueTransformer(getDeclaredField(access.findClassByName("jdk.internal.logger.LazyLoggers"), "provider"),
                (receiver, value) -> finder);
    }

    private static Field getDeclaredField(Class<?> type, String name) {
        try {
            return type.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("The JDK's logger finder is no longer in " + type.getName() + "." + name, e);
        }
    }

    @Override
    public void beforeImageWrite(BeforeImageWriteAccess access) {
        MobileMetadataSelection selection = MobilePackageFeature.getSelection();
        List<Path> linked = new ArrayList<>();
        List<String> leftOff = new ArrayList<>();
        archives.forEach((name, archive) -> {
            Map<String, Path> objects = archiveObjects.get(name);
            List<String> sources = List.copyOf(objects.keySet());
            List<String> included = selection == null ? sources : filterIncludedSources(sources, selection.getExcludedFiles(name));
            if (included.isEmpty()) {
                leftOff.add(archive.getFileName().toString());
            } else {
                List<String> archiver = createArchiverCommand(archive);
                included.forEach(source -> archiver.add(objects.get(source).toString()));
                run(archiver);
                linked.add(archive);
            }
        });
        if (!leftOff.isEmpty()) {
            System.out.println("MobileLinkFeature: leaves off " + String.join(", ", leftOff));
        }
        if (linked.isEmpty() && prebuiltArchives.isEmpty()) {
            return;
        }
        // Both linkers merge this list with the export list of native-image, which keeps the entry points
        List<String> options = new ArrayList<>();
        Path exports = ImageSingletons.lookup(NativeLibraries.class).tempDirectory.resolve("shims-exports");
        if (Platform.includedIn(Platform.ANDROID.class)) {
            options.add("-Wl,--whole-archive");
            linked.forEach(archive -> options.add(archive.toString()));
            options.add("-Wl,--no-whole-archive");
            options.add("-landroid");
            write(exports, createAndroidExports(selection == null ? Set.of() : selection.getAndroidExports()));
            options.add("-Wl,--version-script," + exports);
        } else {
            linked.forEach(archive -> options.add("-Wl,-force_load," + archive));
            write(exports, createIosExports(selection == null ? Set.of() : selection.getIosExports()));
            options.add("-Wl,-exported_symbols_list," + exports);
        }
        prebuiltArchives.forEach(archive -> options.add(archive.toString()));
        ((BeforeImageWriteAccessImpl) access).registerLinkerInvocationTransformer(linkerInvocation -> {
            options.forEach(linkerInvocation::addNativeLinkerOption);
            return linkerInvocation;
        });
    }

    // A linker version script
    static String createAndroidExports(Set<String> functions) {
        StringBuilder script = new StringBuilder("{\n  global:\n    JNI_OnLoad;\n    JNI_OnLoad_*;\n    Java_*;\n");
        functions.forEach(function -> script.append("    ").append(function).append(";\n"));
        return script.append("};\n").toString();
    }

    // ld64 fails on a listed name without a wildcard that no archive defines
    static String createIosExports(Set<String> functions) {
        StringBuilder list = new StringBuilder("_JNI_OnLoad*\n_Java_*\n");
        functions.forEach(function -> list.append("_").append(function).append("\n"));
        return list.toString();
    }

    // The native sources of an entry that the selection keeps, in their order
    static List<String> filterIncludedSources(List<String> sources, Set<String> excluded) {
        return sources.stream().filter(source -> !excluded.contains(source)).toList();
    }

    // The META-INF/mobile/native directory of the entry, or null without one. For a jar it is extracted into the
    // directory of the entry.
    private static Path findNativeSources(Path classPathEntry, Path directory) {
        try {
            if (Files.isDirectory(classPathEntry)) {
                Path natives = classPathEntry.resolve(NATIVE);
                return Files.isDirectory(natives) ? natives : null;
            } else if (classPathEntry.getFileName().toString().endsWith(".jar") && Files.isRegularFile(classPathEntry)) {
                Path natives = directory.resolve(MobilePackageFeature.getSourceName(classPathEntry)).resolve("native");
                boolean found = false;
                try (ZipFile jar = new ZipFile(classPathEntry.toFile())) {
                    for (ZipEntry entry : jar.stream().filter(entry -> !entry.isDirectory()).toList()) {
                        if (entry.getName().startsWith(NATIVE)) {
                            Path file = natives.resolve(entry.getName().substring(NATIVE.length()));
                            Files.createDirectories(file.getParent());
                            try (InputStream input = jar.getInputStream(entry)) {
                                Files.copy(input, file, StandardCopyOption.REPLACE_EXISTING);
                            }
                            found = true;
                        }
                    }
                }
                return found ? natives : null;
            }
            return null;
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not extract the native sources of " + classPathEntry, ioe);
        }
    }

    // The sorted lib*.a files in the os directory of a class path entry
    static List<Path> findPrebuiltArchives(Path sources, String os) {
        Path directory = sources.resolve(os);
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> list = Files.list(directory)) {
            return list.filter(file -> {
                String name = file.getFileName().toString();
                return name.startsWith("lib") && name.endsWith(".a") && Files.isRegularFile(file);
            }).sorted().toList();
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not list " + directory, ioe);
        }
    }

    // Copies the .cap files under the prefix in a class path entry, a directory or a jar, into the cache directory
    private static void copyCapFiles(Path classPathEntry, String prefix, Path cache) {
        try {
            if (Files.isDirectory(classPathEntry)) {
                Path files = classPathEntry.resolve(prefix);
                if (Files.isDirectory(files)) {
                    try (Stream<Path> list = Files.list(files)) {
                        for (Path file : list.filter(file -> file.toString().endsWith(".cap")).toList()) {
                            Files.createDirectories(cache);
                            Files.copy(file, cache.resolve(file.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
            } else if (classPathEntry.getFileName().toString().endsWith(".jar") && Files.isRegularFile(classPathEntry)) {
                try (ZipFile jar = new ZipFile(classPathEntry.toFile())) {
                    for (ZipEntry entry : jar.stream().filter(entry -> isCapFile(entry.getName(), prefix)).toList()) {
                        Files.createDirectories(cache);
                        try (InputStream input = jar.getInputStream(entry)) {
                            Files.copy(input, cache.resolve(entry.getName().substring(prefix.length())), StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
            }
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not copy the CAP cache files of " + classPathEntry + " to " + cache, ioe);
        }
    }

    private static boolean isCapFile(String name, String prefix) {
        return name.startsWith(prefix) && name.endsWith(".cap") && name.indexOf('/', prefix.length()) < 0;
    }

    // Compiles the *.c and *.m files in the common and the target directory of a class path entry into objects, which
    // are archived as lib<name>.a before the image is written
    private void compile(String name, Path sources, String target, List<String> compiler, Path directory) {
        List<Path> files = new ArrayList<>();
        for (Path subdirectory : List.of(sources.resolve("common"), sources.resolve(target))) {
            if (Files.isDirectory(subdirectory)) {
                try (Stream<Path> list = Files.list(subdirectory)) {
                    list.filter(file -> file.toString().endsWith(".c") || file.toString().endsWith(".m")).sorted().forEach(files::add);
                } catch (IOException ioe) {
                    throw new UncheckedIOException("Could not list " + subdirectory, ioe);
                }
            }
        }
        if (files.isEmpty()) {
            return;
        }
        Path objects = directory.resolve("objects");
        createDirectories(objects);
        Map<String, Path> sourceObjects = new LinkedHashMap<>();
        for (Path file : files) {
            Path object = objects.resolve(file.getParent().getFileName() + "_" + file.getFileName() + ".o");
            List<String> command = new ArrayList<>(compiler);
            command.addAll(List.of("-I" + sources.resolve("common"), "-o", object.toString(), file.toString()));
            String warnings = run(command);
            if (!warnings.isEmpty()) {
                System.out.println("MobileLinkFeature: " + name + "\n" + warnings);
            }
            sourceObjects.put("native/" + file.getParent().getFileName() + "/" + file.getFileName(), object);
        }
        archives.put(name, directory.resolve("lib" + name.replaceAll("[^A-Za-z0-9_]", "_") + ".a"));
        archiveObjects.put(name, sourceObjects);
    }

    // The archiver command of the image toolchain, to which the objects are added
    private static List<String> createArchiverCommand(Path archive) {
        List<String> archiver = new ArrayList<>();
        if (Platform.includedIn(Platform.ANDROID.class)) {
            String compilerPath = (String) getOptionValue("CCompilerPath");
            archiver.add(compilerPath != null ? Path.of(compilerPath).resolveSibling("llvm-ar").toString() : "llvm-ar");
            archiver.addAll(List.of("rcs", archive.toString()));
        } else {
            archiver.addAll(List.of("xcrun", "libtool", "-static", "-o", archive.toString()));
        }
        return archiver;
    }

    // The compiler command for the target of the image. On iOS it has the SDK and target that
    // jdk-mobile-libs links with
    private static List<String> createCompilerCommand() {
        List<String> command = new ArrayList<>();
        String compiler = (String) getOptionValue("CCompilerPath");
        command.add(compiler != null ? compiler : "clang");
        command.addAll(getValues(getOptionValue("CCompilerOption")));
        command.addAll(List.of("-c", "-O2", "-Wall"));
        if (Platform.includedIn(Platform.ANDROID.class)) {
            command.add("-fPIC");
        } else {
            String triple = readCompilerTriple();
            if (!triple.contains("-ios")) {
                command.add("--target=arm64-apple-ios" + getIosMinimumVersion());
            }
            String sdk = triple.endsWith("-simulator") ? "iphonesimulator" : "iphoneos";
            command.addAll(List.of("-isysroot", run(List.of("xcrun", "--sdk", sdk, "--show-sdk-path"))));
            // -fmodules records the frameworks in the objects, so the link of the image needs no list of them
            command.addAll(List.of("-fobjc-arc", "-fmodules"));
            Path jdk = Path.of(System.getProperty("java.home"), "include");
            command.addAll(List.of("-I" + jdk, "-I" + jdk.resolve("darwin")));
        }
        return command;
    }

    // The minimum iOS version of the native code and the framework. This is the version in the --target of the
    // compiler, e.g. 16.0 for arm64-apple-ios16.0-simulator. Without a version it is 15.0, the lowest one that
    // jdk-mobile-libs and MobileFxHost support
    static String getIosMinimumVersion() {
        String minimum = iosMinimum;
        if (minimum == null) {
            Matcher target = IOS_TARGET.matcher(readCompilerTriple());
            iosMinimum = minimum = target.find() ? target.group(1) : "15.0";
        }
        return minimum;
    }

    static String getOsDirectory() {
        if (Platform.includedIn(Platform.ANDROID.class)) {
            return "android";
        }
        return readCompilerTriple().endsWith("-simulator") ? "ios-simulator" : "ios";
    }

    // The target triple of the C compiler that native-image links with, such as arm64-apple-ios16.0-simulator. It shows
    // whether the image is for the simulator or for a device
    private static String readCompilerTriple() {
        List<String> command = new ArrayList<>();
        String compiler = (String) getOptionValue("CCompilerPath");
        command.add(compiler != null ? compiler : "clang");
        command.addAll(getValues(getOptionValue("CCompilerOption")));
        command.add("-dumpmachine");
        return run(command);
    }

    private static String run(List<String> command) {
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            if (process.waitFor() != 0) {
                throw UserError.abort("Could not run %s%n%s", String.join(" ", command), output);
            }
            return output;
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not run " + command.get(0), ioe);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ie);
        }
    }

    // Reflective because the option key moved to another package and module in 25.4
    static Object getOptionValue(String name) {
        return getOptionValue(SubstrateOptions.class, name);
    }

    private static Object getCapOptionValue(String name) {
        try {
            return getOptionValue(Class.forName("com.oracle.svm.hosted.c.CAnnotationProcessorCache$Options"), name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Could not read -H:" + name, e);
        }
    }

    private static Object getOptionValue(Class<?> options, String name) {
        try {
            Field option = options.getField(name);
            return option.getType().getMethod("getValue").invoke(option.get(null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not read -H:" + name, e);
        }
    }

    private static List<String> getValues(Object multiOptionValue) {
        try {
            return ((List<?>) multiOptionValue.getClass().getMethod("values").invoke(multiOptionValue)).stream()
                    .map(String.class::cast)
                    .toList();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not read the values of " + multiOptionValue, e);
        }
    }

    private static void createDirectories(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not create " + directory, ioe);
        }
    }

    private static void write(Path file, String content) {
        try {
            Files.writeString(file, content);
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not write " + file, ioe);
        }
    }

}
