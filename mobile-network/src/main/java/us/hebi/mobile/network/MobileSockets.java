package us.hebi.mobile.network;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.net.DatagramSocket;
import java.net.SocketException;

/**
 * What UDP on the local network needs from the OS. The module brings Android's INTERNET and
 * CHANGE_WIFI_MULTICAST_STATE permissions and the local network usage description of iOS.
 * <p>
 * It also registers the http and https URL handlers in every image, without which HttpURLConnection
 * and JavaFX Image(url) fail on https. HttpClient works without them.
 * <p>
 * Its methods run on the caller's thread and call nothing back, MobilePlatform's class doc has the
 * threads of the modules that do.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Reachable(condition = Object.class, memberAccess = MemberAccess.ALL_DECLARED_CONSTRUCTORS,
        classNames = {"sun.net.www.protocol.http.Handler", "sun.net.www.protocol.https.Handler"})
public final class MobileSockets {

    /**
     * Lets multicast and broadcast packets through Android's WiFi filter, which some phones drop
     * without it (hebi-android-input-app#29), by holding its multicast lock. It costs battery while
     * enabled. Not counted, a second call changes nothing. Does nothing on iOS and the desktop
     */
    public static void setMulticastEnabled(boolean enabled) {
        setMulticastLock0(enabled ? 1 : 0);
    }

    /**
     * Sets SO_RCVBUF, which DatagramSocket.setReceiveBufferSize alone can't do on iOS: the JDK
     * caps it at 64 KB there (its BSD code finds no kern.ipc.maxsockbuf). That is about 40 full
     * packets, so a burst such as a video key frame or the feedback of many devices is dropped
     * by the system while the reader is busy. iOS therefore sets it on the socket's descriptor,
     * and with a quarter of the size where the system refuses the whole. Android and the desktop
     * go through the JDK, Android clamps to net.core.rmem_max.
     *
     * @return [bytes] the size the OS reports afterwards, on Android twice what was asked for as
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

    private MobileSockets() {
    }

    // ================== NATIVE SECTION ==================

    private static int setReceiveBuffer0(int fd, int bytes) {
        return -1; // refused
    }

    // The open socket's descriptor, which the JDK keeps private, -1 for a socket without a channel
    // (a DatagramSocketImplFactory), which keeps the JDK's buffer
    private static int fd0(DatagramSocket socket) {
        return -1;
    }

    private static void setMulticastLock0(int held) {
    }

}

// see META-INF/mobile/native/android/mobile_network.c
@Platforms(Platform.ANDROID.class)
@TargetClass(MobileSockets.class)
final class MobileSocketsAndroid {

    @Substitute
    @CFunction("mobile_network_set_multicast_lock")
    private static native void setMulticastLock0(int held);

}

// see META-INF/mobile/native/ios/mobile_network.c
@Platforms(Platform.IOS.class)
@TargetClass(MobileSockets.class)
final class MobileSocketsIos {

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
