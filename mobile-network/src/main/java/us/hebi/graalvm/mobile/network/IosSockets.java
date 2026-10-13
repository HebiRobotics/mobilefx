package us.hebi.graalvm.mobile.network;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;

import java.net.DatagramSocket;

/**
 * The descriptor of a UDP socket, which the JDK keeps private. The iOS image reads it from the
 * socket's delegate, a DatagramSocketAdaptor around a DatagramChannelImpl (same fields in JDK 23
 * and 25). A JDK that renames one of them fails the iOS build at these aliases.
 *
 * @author Florian Enner
 * @since 09 Oct 2026
 */
final class IosSockets {

    /**
     * @return the open socket's descriptor in the iOS image, -1 elsewhere and for a socket without
     * a channel (a DatagramSocketImplFactory), which keeps the JDK's buffer
     */
    static int fd(DatagramSocket socket) {
        return -1;
    }

    private IosSockets() {
    }

}

@Platforms(Platform.IOS.class)
@TargetClass(IosSockets.class)
final class Target_us_hebi_graalvm_mobile_network_IosSockets {

    @Substitute
    static int fd(DatagramSocket socket) {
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
