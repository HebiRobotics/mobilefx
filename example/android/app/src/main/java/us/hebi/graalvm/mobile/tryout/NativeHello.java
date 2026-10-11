package us.hebi.graalvm.mobile.tryout;

/**
 * The app's JNI function in libhello.so, see src/main/native/android/hello_host.c
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
final class NativeHello {

    static native String hello(long thread);

    private NativeHello() {
    }

}
