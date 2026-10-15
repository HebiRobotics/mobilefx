package us.hebi.mobile.platform;

import com.oracle.svm.core.SubstrateOptions;
import com.oracle.svm.core.jdk.PlatformNativeLibrarySupport;
import com.oracle.svm.core.util.UserError;
import com.oracle.svm.hosted.FeatureImpl.BeforeAnalysisAccessImpl;
import com.oracle.svm.hosted.FeatureImpl.BeforeImageWriteAccessImpl;
import com.oracle.svm.hosted.c.NativeLibraries;
import org.graalvm.nativeimage.ImageSingletons;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.hosted.Feature;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Links the app's native shims into the shared library native-image builds for Android or iOS.
 * Every native/&lt;os&gt;/lib&lt;name&gt;.a on the class path, the layout Gluon Substrate links,
 * becomes part of the image. One with a JNI_OnLoad_&lt;name&gt; is a builtin JNI library: the image
 * calls its Java_* functions directly and System.loadLibrary finds its JNI_OnLoad_&lt;name&gt;. The
 * archives are linked whole, because the host calls into them as well (JNI functions of its own,
 * Objective-C classes), and their JNI symbols are exported, as are the functions of
 * mobile_platform.h that a host calls. iOS simulator builds take the archives from
 * native/ios-simulator.
 * <p>
 * Activated with --features=us.hebi.mobile.platform.NativeArchiveFeature, so Substrate builds of
 * the same jars do not see it. Named in --features, not API.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class NativeArchiveFeature implements Feature {

    // A JNI function name up to its overload signature, which starts with a double underscore
    private static final Pattern JNI_FUNCTION = Pattern.compile("Java_((?:[A-Za-z0-9]|_(?!_))+)");

    private final List<Path> archives = new ArrayList<>();

    @Override
    public boolean isInConfiguration(IsInConfigurationAccess access) {
        return Platform.includedIn(Platform.ANDROID.class) || Platform.includedIn(Platform.IOS.class);
    }

    @Override
    public void duringSetup(DuringSetupAccess access) {
        Path directory = ImageSingletons.lookup(NativeLibraries.class).tempDirectory.resolve("shims");
        String nativeDirectory = "native/" + osDirectory() + "/";
        for (Path entry : access.getApplicationClassPath()) {
            extractArchives(entry, nativeDirectory, directory);
        }

        // The prefixes are matched against the whole JNI name, so the defined functions themselves are the most exact ones
        Method addBuiltinPrefix = builtinPrefixMethod();
        for (Path archive : archives) {
            for (String function : jniFunctions(archive)) {
                try {
                    addBuiltinPrefix.invoke(PlatformNativeLibrarySupport.singleton(), function);
                } catch (ReflectiveOperationException roe) {
                    throw new IllegalStateException("Could not register the builtin JNI function " + function, roe);
                }
            }
        }
    }

    // GraalVM 25.3 renamed addBuiltinPkgNativePrefix to addBuiltinNativePrefix
    private static Method builtinPrefixMethod() {
        for (String name : List.of("addBuiltinNativePrefix", "addBuiltinPkgNativePrefix")) {
            try {
                return PlatformNativeLibrarySupport.class.getMethod(name, String.class);
            } catch (NoSuchMethodException nsme) {
                // the other spelling
            }
        }
        throw UserError.abort("This GraalVM has no PlatformNativeLibrarySupport method to register a builtin JNI prefix with");
    }

    @Override
    public void beforeAnalysis(BeforeAnalysisAccess access) {
        NativeLibraries nativeLibraries = ((BeforeAnalysisAccessImpl) access).getNativeLibraries();
        // Not on a library path, so native-image does not link them a second time next to the whole
        // archives. Host glue has no JNI_OnLoad_<name> and nothing in Java loads it
        for (Path archive : archives) {
            String library = libraryName(archive);
            if (contents(archive).contains("JNI_OnLoad_" + library)) {
                nativeLibraries.addStaticJniLibrary(library);
            }
        }
    }

    @Override
    public void beforeImageWrite(BeforeImageWriteAccess access) {
        if (archives.isEmpty()) {
            return;
        }
        // Both linkers merge the export list with native-image's own, which keeps the entry points
        List<String> options = new ArrayList<>();
        Path exports = ImageSingletons.lookup(NativeLibraries.class).tempDirectory.resolve("shims-exports");
        if (Platform.includedIn(Platform.ANDROID.class)) {
            options.add("-Wl,--whole-archive");
            archives.forEach(archive -> options.add(archive.toString()));
            options.add("-Wl,--no-whole-archive");
            write(exports, "{\n  global:\n    JNI_OnLoad;\n    JNI_OnLoad_*;\n    Java_*;\n    mobile_platform_thread;\n    mobile_platform_add_start_param;\n};\n");
            options.add("-Wl,--version-script," + exports);
        } else {
            archives.forEach(archive -> options.add("-Wl,-force_load," + archive));
            // ld64 fails on a listed name without a wildcard that no archive defines
            write(exports, "_JNI_OnLoad*\n_Java_*\n_mobile_platform_start\n_mobile_platform_thread\n_mobile_platform_add_start_param\n_mobile_platform_open_url\n");
            options.add("-Wl,-exported_symbols_list," + exports);
        }
        ((BeforeImageWriteAccessImpl) access).registerLinkerInvocationTransformer(linkerInvocation -> {
            options.forEach(linkerInvocation::addNativeLinkerOption);
            return linkerInvocation;
        });
    }

    private void extractArchives(Path classPathEntry, String nativeDirectory, Path directory) {
        try {
            if (Files.isDirectory(classPathEntry)) {
                Path natives = classPathEntry.resolve(nativeDirectory);
                if (Files.isDirectory(natives)) {
                    try (Stream<Path> files = Files.list(natives)) {
                        for (Path file : files.filter(NativeArchiveFeature::isArchive).toList()) {
                            try (InputStream input = Files.newInputStream(file)) {
                                copy(input, file.getFileName().toString(), directory);
                            }
                        }
                    }
                }
            } else if (classPathEntry.getFileName().toString().endsWith(".jar") && Files.isRegularFile(classPathEntry)) {
                try (ZipFile jar = new ZipFile(classPathEntry.toFile())) {
                    for (ZipEntry entry : jar.stream().toList()) {
                        String name = entry.getName();
                        if (name.startsWith(nativeDirectory) && name.indexOf('/', nativeDirectory.length()) < 0 && isArchive(Path.of(name))) {
                            try (InputStream input = jar.getInputStream(entry)) {
                                copy(input, name.substring(nativeDirectory.length()), directory);
                            }
                        }
                    }
                }
            }
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not extract the shims of " + classPathEntry, ioe);
        }
    }

    private void copy(InputStream input, String fileName, Path directory) throws IOException {
        Path archive = directory.resolve(fileName);
        if (archives.contains(archive)) {
            throw UserError.abort("Two class path entries contain the shim " + fileName);
        }
        Files.createDirectories(directory);
        Files.copy(input, archive, StandardCopyOption.REPLACE_EXISTING);
        archives.add(archive);
    }

    private static boolean isArchive(Path file) {
        String name = file.getFileName().toString();
        return name.startsWith("lib") && name.endsWith(".a");
    }

    private static String libraryName(Path archive) {
        String name = archive.getFileName().toString();
        return name.substring("lib".length(), name.length() - ".a".length());
    }

    // The archive's symbol and string tables carry every defined name, a stray match costs nothing
    private static Set<String> jniFunctions(Path archive) {
        Set<String> functions = new TreeSet<>();
        Matcher matcher = JNI_FUNCTION.matcher(contents(archive));
        while (matcher.find()) {
            functions.add(matcher.group(1));
        }
        return functions;
    }

    // Latin-1 keeps one char per byte, enough to find symbol names
    private static String contents(Path archive) {
        try {
            return new String(Files.readAllBytes(archive), StandardCharsets.ISO_8859_1);
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not read " + archive, ioe);
        }
    }

    private static String osDirectory() {
        if (Platform.includedIn(Platform.ANDROID.class)) {
            return "android";
        }
        return compilerTriple().endsWith("-simulator") ? "ios-simulator" : "ios";
    }

    // The C compiler native-image links with tells the iOS simulator from a device
    private static String compilerTriple() {
        List<String> command = new ArrayList<>();
        String compiler = (String) optionValue("CCompilerPath");
        command.add(compiler != null ? compiler : "clang");
        command.addAll(values(optionValue("CCompilerOption")));
        command.add("-dumpmachine");
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            if (process.waitFor() != 0) {
                throw UserError.abort("Could not run " + String.join(" ", command) + "\n" + output);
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
    static Object optionValue(String name) {
        try {
            Field option = SubstrateOptions.class.getField(name);
            return option.getType().getMethod("getValue").invoke(option.get(null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not read -H:" + name, e);
        }
    }

    private static List<String> values(Object multiOptionValue) {
        try {
            return ((List<?>) multiOptionValue.getClass().getMethod("values").invoke(multiOptionValue)).stream()
                    .map(String.class::cast)
                    .toList();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not read the values of " + multiOptionValue, e);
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
