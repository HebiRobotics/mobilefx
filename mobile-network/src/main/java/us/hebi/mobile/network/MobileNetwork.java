package us.hebi.mobile.network;

import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.c.function.CFunction;

import java.net.DatagramSocket;
import java.net.SocketException;

/**
 * What UDP on the local network needs from the OS. The module brings Android's INTERNET and
 * CHANGE_WIFI_MULTICAST_STATE permissions and the local network usage description of iOS.
 * <p>
 * Its methods run on the caller's thread and call nothing back, MobilePlatform's class doc has the
 * threads of the modules that do.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileNetwork {

    /**
     * Lets multicast and broadcast packets through Android's WiFi filter, which some phones drop
     * without it (hebi-android-input-app#29). It costs battery while held. Not counted, a second
     * call changes nothing. Does nothing on iOS
     */
    public static void acquireMulticastLock() {
        if (Platform.includedIn(Platform.ANDROID.class)) {
            setMulticastLockNative(1);
        }
    }

    public static void releaseMulticastLock() {
        if (Platform.includedIn(Platform.ANDROID.class)) {
            setMulticastLockNative(0);
        }
    }

    /**
     * Sets SO_RCVBUF, which DatagramSocket.setReceiveBufferSize alone can't do on iOS: the JDK
     * caps it at 64 KB there (its BSD code finds no kern.ipc.maxsockbuf). That is about 40 full
     * packets, so a burst such as a video key frame or the feedback of many devices is dropped
     * by the system while the reader is busy. iOS therefore sets it on the socket's descriptor,
     * and with a quarter of the size where the system refuses the whole. Android goes through
     * the JDK and clamps to net.core.rmem_max.
     *
     * @return [bytes] the size the OS reports afterwards, on Android twice what was asked for as
     * on every Linux
     */
    public static int setReceiveBufferSize(DatagramSocket socket, int bytes) throws SocketException {
        socket.setReceiveBufferSize(bytes);
        int fd = IosSockets.fd(socket);
        if (Platform.includedIn(Platform.IOS.class) && fd >= 0) {
            // ENOBUFS above kern.ipc.maxsockbuf
            int granted = setReceiveBufferNative(fd, bytes);
            if (granted < 0) {
                granted = setReceiveBufferNative(fd, bytes / 4);
            }
            if (granted > 0) {
                return granted;
            }
        }
        return socket.getReceiveBufferSize();
    }

    // see src/main/native/android/mobile_network.c
    @CFunction("mobile_network_set_multicast_lock")
    private static native void setMulticastLockNative(int held);

    // see src/main/native/ios/mobile_network.c, -1 when refused
    @CFunction("mobile_network_set_receive_buffer")
    private static native int setReceiveBufferNative(int fd, int bytes);

    private MobileNetwork() {
    }

}
