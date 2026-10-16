package us.hebi.graalvm.mobile.tryout;

/**
 * The app's JNI functions in libhello.so, see src/main/native/android/hello_host.c. Any thread
 * may call them after MobileHost.start.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
final class NativeHello {

    static native String hello();

    static native int callers();

    private NativeHello() {
    }

}
