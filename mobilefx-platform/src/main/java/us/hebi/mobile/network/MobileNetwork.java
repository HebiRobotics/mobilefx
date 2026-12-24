package us.hebi.mobile.network;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;

import java.net.DatagramSocket;
import java.net.SocketException;

/**
 * Settings that apps need for UDP on the local network, such as the multicast lock and a larger receive buffer. It also
 * adds support for http and https URLs to native images.
 * <p>
 * The multicast and buffer methods add the CHANGE_WIFI_MULTICAST_STATE permission on Android and the local network
 * usage description on iOS. Every app has the INTERNET permission.
 * <p>
 * All methods run on the calling thread, and there are no callbacks.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileNetwork {

    /**
     * Adds the http and https URL handlers to a native image. URL.openConnection, URL.openStream, and the JavaFX
     * Image(url) need the handlers for http and https, but HttpClient works without them. This also adds the TLS code
     * to the image. Does nothing on the JVM.
     */
    public static void enableUrlProtocols() {
        UrlProtocols.enabled = true;
    }

    /**
     * Lets multicast and broadcast packets through the WiFi filter of Android by holding the multicast lock. Some
     * phones drop these packets without the lock. The lock costs battery while it is enabled.
     * <p>
     * Calls are not counted, so a second call with the same value changes nothing. Does nothing on iOS and the desktop.
     */
    public static void setMulticastEnabled(boolean enabled) {
        setMulticastLock0(enabled ? 1 : 0);
    }

    /**
     * Sets the size of the receive buffer of a UDP socket (SO_RCVBUF). On iOS the JDK limits it to 64 KB, which is only
     * about 40 full packets and can cause bursts like a video key frame or the feedback of many devices to be dropped.
     * <p>
     * This method avoids the limit by setting the size on the descriptor of the socket. If iOS refuses the size, it
     * tries a quarter of the size. Android and the desktop use the method of the JDK, and Android limits the size to
     * net.core.rmem_max.
     *
     * @return [bytes] the size that the OS reports afterwards. Android and other Linux systems report twice the
     * requested size
     */
    public static int setReceiveBufferSize(DatagramSocket socket, int bytes) throws SocketException {
        socket.setReceiveBufferSize(bytes);
        int fd = fd0(socket);
        if (fd >= 0) {
            // The JDK caps at 64 KB because its BSD code finds no kern.ipc.maxsockbuf. iOS refuses sizes above
            // kern.ipc.maxsockbuf with ENOBUFS
            int granted = setReceiveBuffer0(fd, bytes);
            if (granted < 0) {
                granted = setReceiveBuffer0(fd, bytes / 4);
            }
            if (granted > 0) {
                return granted;
            }
        }
        return socket.getReceiveBufferSize();
    }

    private MobileNetwork() {
    }

    // ================== NATIVE SECTION ==================

    private static int setReceiveBuffer0(int fd, int bytes) {
        return -1; // refused
    }

    // The descriptor of the open socket, which the JDK keeps private. -1 for a socket without a channel (a
    // DatagramSocketImplFactory), which keeps the buffer set by the JDK
    private static int fd0(DatagramSocket socket) {
        return -1;
    }

    private static void setMulticastLock0(int held) {
    }

}

// see META-INF/mobile/native/android/mobile_network.c
@Platforms(Platform.ANDROID.class)
@TargetClass(MobileNetwork.class)
final class MobileNetworkAndroid {

    @Substitute
    @CFunction("mobile_network_set_multicast_lock")
    private static native void setMulticastLock0(int held);

}

// see META-INF/mobile/native/ios/mobile_network.c
@Platforms(Platform.IOS.class)
@TargetClass(MobileNetwork.class)
final class MobileNetworkIos {

    @Substitute
    @CFunction("mobile_network_set_receive_buffer")
    private static native int setReceiveBuffer0(int fd, int bytes);

    // The delegate of the socket is a DatagramSocketAdaptor around a DatagramChannelImpl (same fields in JDK 23 and
    // 25). If a JDK renames one of the fields, the iOS build fails at these aliases
    @Substitute
    private static int fd0(DatagramSocket socket) {
        // The socket() of a channel is the adaptor itself and has no delegate
        Object adaptor = ((Target_java_net_DatagramSocket) (Object) socket).delegate;
        if (adaptor == null) {
            adaptor = socket;
        }
        if (!"sun.nio.ch.DatagramSocketAdaptor".equals(adaptor.getClass().getName())) {
            return -1;
        }
        return ((Target_sun_nio_ch_DatagramSocketAdaptor) adaptor).dc.fdVal;
    }

}

@Platforms(Platform.IOS.class)
@TargetClass(DatagramSocket.class)
final class Target_java_net_DatagramSocket {

    @Alias
    DatagramSocket delegate;

}

@Platforms(Platform.IOS.class)
@TargetClass(className = "sun.nio.ch.DatagramSocketAdaptor")
final class Target_sun_nio_ch_DatagramSocketAdaptor {

    @Alias
    Target_sun_nio_ch_DatagramChannelImpl dc;

}

@Platforms(Platform.IOS.class)
@TargetClass(className = "sun.nio.ch.DatagramChannelImpl")
final class Target_sun_nio_ch_DatagramChannelImpl {

    @Alias
    int fdVal;

}
