package us.hebi.mobile.example.hello;

/**
 * The JNI functions of the app in libhello.so, see META-INF/mobile/native/android/hello_host.c. Any thread
 * may call them after MobileHost.start.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
final class NativeHello {

    static native String hello();

    static native int countCallers();

    private NativeHello() {
    }

}
