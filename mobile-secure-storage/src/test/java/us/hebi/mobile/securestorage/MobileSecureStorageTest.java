package us.hebi.mobile.securestorage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * @author Florian Enner
 * @since 26 Oct 2026
 */
class MobileSecureStorageTest {

    @TempDir
    Path directory;

    @BeforeEach
    void useTempFile() {
        MobileSecureStorage.desktop = new DesktopSecureStorage(directory.resolve(MobileSecureStorage.DESKTOP_FILE));
    }

    @AfterEach
    void forgetTempFile() {
        MobileSecureStorage.desktop = null;
    }

    @Test
    void valuesSurviveANewProcess() {
        byte[] secret = {0, -1, 2, '\n', '='};
        MobileSecureStorage.putString("token", "Grüße=\"a\"\nb");
        MobileSecureStorage.putBytes("secret", secret);
        MobileSecureStorage.putBytes("empty", new byte[0]);
        secret[0] = 9;

        MobileSecureStorage.desktop = new DesktopSecureStorage(directory.resolve(MobileSecureStorage.DESKTOP_FILE));
        assertEquals("Grüße=\"a\"\nb", MobileSecureStorage.getString("token"));
        assertArrayEquals(new byte[]{0, -1, 2, '\n', '='}, MobileSecureStorage.getBytes("secret"));
        assertArrayEquals(new byte[0], MobileSecureStorage.getBytes("empty"));
        assertEquals(Set.of("token", "secret", "empty"), MobileSecureStorage.getKeys());
    }

    @Test
    void onlyTheOwnerReadsTheFile() throws Exception {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"), "no POSIX permissions");
        Path file = directory.resolve("support").resolve(MobileSecureStorage.DESKTOP_FILE);
        MobileSecureStorage.desktop = new DesktopSecureStorage(file);
        MobileSecureStorage.putString("token", "x");
        MobileSecureStorage.putString("token", "y");
        assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(file));
        assertEquals(PosixFilePermissions.fromString("rwx------"), Files.getPosixFilePermissions(file.getParent()));
    }

    @Test
    void getHandsOutACopy() {
        MobileSecureStorage.putBytes("secret", new byte[]{1});
        MobileSecureStorage.getBytes("secret")[0] = 2;
        assertArrayEquals(new byte[]{1}, MobileSecureStorage.getBytes("secret"));
    }

    @Test
    void removeAndClear() {
        MobileSecureStorage.putString("a", "1");
        MobileSecureStorage.putString("b", "2");
        MobileSecureStorage.remove("a");
        assertNull(MobileSecureStorage.getString("a"));
        assertEquals(Set.of("b"), MobileSecureStorage.getKeys());
        MobileSecureStorage.clear();

        MobileSecureStorage.desktop = new DesktopSecureStorage(directory.resolve(MobileSecureStorage.DESKTOP_FILE));
        assertEquals(Set.of(), MobileSecureStorage.getKeys());
    }

}
