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
 * What UDP on the local network needs from the OS, and the http and https URL handlers of an image.
 * Its multicast and buffer calls add Android's CHANGE_WIFI_MULTICAST_STATE permission and the local network
 * usage description of iOS. Every app has INTERNET.
 * <p>
 * Its methods run on the caller's thread and call nothing back. MobilePlatform's class doc describes the
 * threads of the modules that do.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileNetwork {

    /**
     * Puts the http and https URL handlers into a native image. URL.openConnection, openStream, and
     * JavaFX Image(url) need them there for http and https. HttpClient works without them. Adds the TLS
     * code to the image. Does nothing on the JVM
     */
    public static void enableUrlProtocols() {
        UrlProtocols.enabled = true;
    }

    /**
     * Lets multicast and broadcast packets through Android's WiFi filter by holding its multicast
     * lock. Without the lock some phones drop those packets. The lock costs battery while enabled.
     * Not counted, so a second call changes nothing. Does nothing on iOS and the desktop
     */
    public static void setMulticastEnabled(boolean enabled) {
        setMulticastLock0(enabled ? 1 : 0);
    }

    /**
     * Sets SO_RCVBUF, which DatagramSocket.setReceiveBufferSize alone cannot do on iOS, where the
     * JDK caps the buffer at 64 KB (its BSD code finds no kern.ipc.maxsockbuf). That is about 40
     * full packets, so the system drops a burst, such as a video key frame or the feedback of many
     * devices, while the reader is busy. So on iOS this sets it on the socket's descriptor, with a
     * quarter of the size if the system refuses the whole. Android and the desktop go through the
     * JDK, and Android clamps to net.core.rmem_max.
     *
     * @return [bytes] the size the OS reports afterwards, on Android twice the requested size, as
     * on every Linux
     */
    public static int setReceiveBufferSize(DatagramSocket socket, int bytes) throws SocketException {
        socket.setReceiveBufferSize(bytes);
        int fd = fd0(socket);
        if (fd >= 0) {
            // ENOBUFS above kern.ipc.maxsockbuf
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

    // The open socket's descriptor, which the JDK keeps private. -1 for a socket without a channel
    // (a DatagramSocketImplFactory), which keeps the JDK's buffer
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

    // The socket's delegate is a DatagramSocketAdaptor around a DatagramChannelImpl (same fields in
    // JDK 23 and 25). A JDK that renames one of them fails the iOS build at these aliases
    @Substitute
    private static int fd0(DatagramSocket socket) {
        // A channel's socket() is the adaptor itself and has no delegate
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
