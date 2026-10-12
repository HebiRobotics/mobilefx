package us.hebi.graalvm.mobile.example;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.UnmanagedMemory;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.type.CCharPointer;
import us.hebi.graalvm.mobile.platform.MobilePlatform;
import us.hebi.graalvm.mobile.stub.hostlib.HostLibStub;
import us.hebi.graalvm.mobile.stub.inimage.InImageStub;

import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * A shared library whose JDK parts each need a static library from graalvm-static-mobile: the
 * network, zip and NIO lines fail if one is missing. The lines after that go through both stub
 * modules into the OS and back. Hosts start the platform first (mobile_platform_start on iOS,
 * MobileHost.start on Android), then Swift, dart:ffi or any C host calls the hello_* functions of
 * the generated libhello.h, an Android app its own JNI glue in src/main/native/android. Every
 * thread passes its own handle from mobile_platform_thread().
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class Hello {

    static String hello() {
        StringBuilder sb = new StringBuilder();
        sb.append("Hello from ").append(System.getProperty("java.vm.name"))
                .append(' ').append(System.getProperty("java.vm.version"))
                .append("\nos ").append(System.getProperty("os.name")).append(' ').append(System.getProperty("os.arch"))
                .append("\nruntime ").append(Runtime.version()).append(", cpus ").append(Runtime.getRuntime().availableProcessors())
                .append("\ndevice ").append(MobilePlatform.getDeviceKind()).append(' ').append(MobilePlatform.getDeviceModel())
                .append(", ").append(MobilePlatform.getOsName()).append(' ').append(MobilePlatform.getOsVersion())
                .append("\nscreen ").append(screen())
                .append("\nhost ").append(System.getProperty("hello.host"));
        MobilePlatform.addDisplayListener(() -> System.out.println("hello: screen " + screen()));
        try {
            sb.append("\nloopback ").append(InetAddress.getLoopbackAddress());
        } catch (Throwable t) {
            sb.append("\nloopback failed: ").append(t);
        }
        try {
            sb.append("\nzip ").append(zipRoundTrip());
        } catch (Throwable t) {
            sb.append("\nzip failed: ").append(t);
        }
        try {
            Path file = Files.createTempFile("hello", ".txt");
            Files.writeString(file, "nio");
            sb.append("\nnio ").append(Files.readString(file)).append(' ').append(file);
            Files.delete(file);
        } catch (Throwable t) {
            sb.append("\nnio failed: ").append(t);
        }
        try {
            double battery = InImageStub.batteryLevel();
            InImageStub.startTicks(TICKS, TICK_PERIOD_MS);
            int ticks = InImageStub.awaitTicks(TICKS, TICK_TIMEOUT_MS);
            sb.append("\ninimage battery ").append(battery)
                    .append("\ninimage ticks ").append(ticks).append('/').append(TICKS).append(" on ").append(InImageStub.getTickThread());
        } catch (Throwable t) {
            sb.append("\ninimage failed: ").append(t);
        }
        try {
            double battery = HostLibStub.batteryLevel();
            HostLibStub.startTicks(TICKS, TICK_PERIOD_MS);
            int ticks = HostLibStub.awaitTicks(TICKS, TICK_TIMEOUT_MS);
            sb.append("\nhostlib battery ").append(battery)
                    .append("\nhostlib ticks ").append(ticks).append('/').append(TICKS).append(" on ").append(HostLibStub.getTickThread());
        } catch (Throwable t) {
            sb.append("\nhostlib failed: ").append(t);
        }
        return sb.toString();
    }

    private static String screen() {
        return MobilePlatform.getScreenWidth() + "x" + MobilePlatform.getScreenHeight() + " px at " + MobilePlatform.getScreenDensity()
                + (MobilePlatform.isLandscape() ? ", landscape" : ", portrait") + (MobilePlatform.isDark() ? ", dark" : ", light");
    }

    private static String zipRoundTrip() throws Exception {
        byte[] input = "hello hello hello hello hello".getBytes(StandardCharsets.UTF_8);
        Deflater deflater = new Deflater();
        deflater.setInput(input);
        deflater.finish();
        byte[] buffer = new byte[256];
        int compressed = deflater.deflate(buffer);
        deflater.end();
        Inflater inflater = new Inflater();
        inflater.setInput(buffer, 0, compressed);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] chunk = new byte[256];
        while (!inflater.finished()) {
            out.write(chunk, 0, inflater.inflate(chunk));
        }
        inflater.end();
        return input.length + " -> " + compressed + " -> " + out.size();
    }

    // The caller releases the string with hello_free

    @CEntryPoint(name = "hello_string")
    static CCharPointer helloString(IsolateThread thread) {
        byte[] bytes = hello().getBytes(StandardCharsets.UTF_8);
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
     * @return how many threads of the host called this so far, the calling one included
     */
    @CEntryPoint(name = "hello_callers")
    static int callers(IsolateThread thread) {
        callers.add(Thread.currentThread());
        return callers.size();
    }

    private static final Set<Thread> callers = ConcurrentHashMap.newKeySet();
    private static final int TICKS = 3;
    private static final int TICK_PERIOD_MS = 50;
    private static final int TICK_TIMEOUT_MS = 2000;

}
