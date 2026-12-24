package us.hebi.mobile.example.hello;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.UnmanagedMemory;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.type.CCharPointer;
import us.hebi.mobile.platform.MobilePlatform;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A shared library that returns what MobilePlatform knows about the phone. It is an example for hosts with a separate
 * UI that do not use {@code MobileApplication}, so it does not use JavaFX on purpose.
 * <p>
 * The host starts the platform first, with mobile_platform_start on iOS or MobileHost.start on Android. After that,
 * Swift, dart:ffi, or any C host can call the hello_* functions of the generated Hello.h. Android apps call the JNI
 * glue in META-INF/mobile/native/android instead. Every thread has to pass the handle that mobile_platform_thread()
 * returns on that thread.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class Hello {

    static String describePlatform() {
        return "Hello from " + System.getProperty("java.vm.name") + ' ' + System.getProperty("java.vm.version")
                + "\ndevice " + MobilePlatform.getDeviceKind().orElse(null) + ' ' + MobilePlatform.getDeviceModel().orElse(null)
                + "\nos " + MobilePlatform.getOsName().orElse(null) + ' ' + MobilePlatform.getOsVersion().orElse(null)
                + "\nscreen " + MobilePlatform.getScreenWidth() + "x" + MobilePlatform.getScreenHeight() + " px at " + MobilePlatform.getScreenDensity()
                + (MobilePlatform.isLandscape() ? ", landscape" : ", portrait") + (MobilePlatform.isSystemDark() ? ", dark" : ", light")
                + "\nhost " + System.getProperty("hello.host");
    }

    // the caller has to release the string with hello_free

    @CEntryPoint(name = "hello_string")
    static CCharPointer helloString(IsolateThread thread) {
        byte[] bytes = describePlatform().getBytes(StandardCharsets.UTF_8);
        CCharPointer result = UnmanagedMemory.malloc(bytes.length + 1);
        for (int i = 0; i < bytes.length; i++) {
            result.write(i, bytes[i]);
        }
        result.write(bytes.length, (byte) 0);
        return result;
    }

    @CEntryPoint(name = "hello_free")
    static void free(IsolateThread thread, CCharPointer string) {
        UnmanagedMemory.free(string);
    }

    /**
     * @return the number of host threads that have called this so far, including the calling one
     */
    @CEntryPoint(name = "hello_count_callers")
    static int countCallers(IsolateThread thread) {
        callers.add(Thread.currentThread());
        return callers.size();
    }

    private static final Set<Thread> callers = ConcurrentHashMap.newKeySet();

}
