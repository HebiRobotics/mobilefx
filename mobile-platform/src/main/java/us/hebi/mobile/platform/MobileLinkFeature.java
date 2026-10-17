package us.hebi.mobile.platform;

import com.oracle.svm.core.SubstrateOptions;
import com.oracle.svm.core.util.UserError;
import com.oracle.svm.hosted.FeatureImpl.BeforeImageWriteAccessImpl;
import com.oracle.svm.hosted.c.NativeLibraries;
import org.graalvm.nativeimage.ImageSingletons;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.hosted.Feature;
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
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Links the app's native shims into the shared library native-image builds for Android or iOS.
 * Every META-INF/mobile/&lt;os&gt;/lib&lt;name&gt;.a on the class path becomes part of the image.
 * The image calls into them through @CFunction, their JNI functions are for ART on Android. The
 * archives are linked whole, because the host calls into them as well (JNI functions of its own,
 * Objective-C classes), and their JNI symbols are exported, as are the functions of
 * mobile_platform.h that a host calls. iOS simulator builds take the archives from
 * META-INF/mobile/ios-simulator. The image's main class and its main are registered for a host that
 * runs it by name.
 * <p>
 * Activated with --features=us.hebi.mobile.platform.MobileLinkFeature, so Substrate builds of
 * the same jars do not see it. Named in --features, not API.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class MobileLinkFeature implements Feature {

    private final List<Path> archives = new ArrayList<>();

    @Override
    public boolean isInConfiguration(IsInConfigurationAccess access) {
        return Platform.includedIn(Platform.ANDROID.class) || Platform.includedIn(Platform.IOS.class);
    }

    @Override
    public void duringSetup(DuringSetupAccess access) {
        Path directory = ImageSingletons.lookup(NativeLibraries.class).tempDirectory.resolve("shims");
        String nativeDirectory = "META-INF/mobile/" + osDirectory() + "/";
        for (Path entry : access.getApplicationClassPath()) {
            extractArchives(entry, nativeDirectory, directory);
        }
    }

    // The host names the image's main class, whose main mobilefx-host's launcher runs by name
    @Override
    public void beforeAnalysis(BeforeAnalysisAccess access) {
        String name = (String) optionValue("Class");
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
                        for (Path file : files.filter(MobileLinkFeature::isArchive).toList()) {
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
