package us.hebi.mobile.ui.host;

import javafx.application.Application;
import org.graalvm.nativeimage.hosted.Feature;
import org.graalvm.nativeimage.hosted.RuntimeReflection;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Makes every Application subclass on the class path launchable by the name the host passes to
 * mobile_jfx_launch, so an app registers nothing for it.
 * <p>
 * Named in --features, not API.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class MobileFxFeature implements Feature {

    @Override
    public void beforeAnalysis(BeforeAnalysisAccess access) {
        for (Path entry : access.getApplicationClassPath()) {
            for (String name : classNames(entry)) {
                Class<?> type = access.findClassByName(name);
                if (type != null && Application.class.isAssignableFrom(type) && !Modifier.isAbstract(type.getModifiers())) {
                    RuntimeReflection.register(type);
                    RuntimeReflection.registerForReflectiveInstantiation(type);
                }
            }
        }
    }

    private static List<String> classNames(Path classPathEntry) {
        try {
            if (Files.isDirectory(classPathEntry)) {
                try (Stream<Path> files = Files.walk(classPathEntry)) {
                    return files.map(file -> classPathEntry.relativize(file).toString().replace('\\', '/'))
                            .filter(MobileFxFeature::isClass)
                            .map(MobileFxFeature::className)
                            .toList();
                }
            } else if (Files.isRegularFile(classPathEntry)) {
                try (ZipFile jar = new ZipFile(classPathEntry.toFile())) {
                    return jar.stream().map(ZipEntry::getName)
                            .filter(MobileFxFeature::isClass)
                            .map(MobileFxFeature::className)
                            .toList();
                }
            }
            return List.of();
        } catch (IOException ioe) {
            throw new UncheckedIOException("Could not list the classes of " + classPathEntry, ioe);
        }
    }

    private static boolean isClass(String entryName) {
        return entryName.endsWith(".class") && !entryName.startsWith("META-INF/") && !entryName.endsWith("module-info.class");
    }

    private static String className(String entryName) {
        return entryName.substring(0, entryName.length() - ".class".length()).replace('/', '.');
    }

}
