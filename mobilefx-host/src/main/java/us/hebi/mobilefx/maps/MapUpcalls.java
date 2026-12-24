package us.hebi.mobilefx.maps;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.ObjectHandle;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CDoublePointer;

/**
 * Function pointers to the upcalls of MapView for mobilefx_maps_create. They are in a separate class, so only an image
 * that creates a map includes them.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Platforms({ANDROID.class, IOS.class})
final class MapUpcalls {

    static int create(ObjectHandle handle, int dark) {
        return create0(handle, dark, ON_CAMERA.getFunctionPointer(), ON_PRESS.getFunctionPointer(),
                ON_UNREGISTER.getFunctionPointer(), ON_QUERY.getFunctionPointer(), ON_SNAPSHOT.getFunctionPointer(),
                ON_MARKER.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobilefx_maps.c and ios/mobilefx_maps.m
    @CFunction("mobilefx_maps_create")
    private static native int create0(ObjectHandle handle, int dark, CFunctionPointer onCamera,
            CFunctionPointer onPress, CFunctionPointer onUnregister, CFunctionPointer onQuery,
            CFunctionPointer onSnapshot, CFunctionPointer onMarker);

    private MapUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_CAMERA = CEntryPointLiteral.create(
            MapView.class, "onCamera", IsolateThread.class, ObjectHandle.class, int.class, double.class, double.class,
            double.class, double.class, double.class, int.class, long.class, CDoublePointer.class, int.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_PRESS = CEntryPointLiteral.create(
            MapView.class, "onPress", IsolateThread.class, ObjectHandle.class, int.class, double.class, double.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_UNREGISTER = CEntryPointLiteral.create(
            MapView.class, "onUnregister", IsolateThread.class, ObjectHandle.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_QUERY = CEntryPointLiteral.create(
            MapView.class, "onQuery", IsolateThread.class, ObjectHandle.class, long.class, CDoublePointer.class,
            int.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_SNAPSHOT = CEntryPointLiteral.create(
            MapView.class, "onSnapshot", IsolateThread.class, ObjectHandle.class, long.class, CCharPointer.class,
            int.class, int.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_MARKER = CEntryPointLiteral.create(
            MapView.class, "onMarker", IsolateThread.class, ObjectHandle.class, int.class, int.class, double.class,
            double.class);

}
