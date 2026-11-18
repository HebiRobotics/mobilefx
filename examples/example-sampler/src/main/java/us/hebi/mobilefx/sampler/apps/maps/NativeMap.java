package us.hebi.mobilefx.sampler.apps.maps;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.mobile.platform.NativeViewHandle;

/**
 * The platform's map at HEBI's office, MapKit's on iOS and Google's on Android, a plain surface there without Play
 * services or an API key. One for the app's life, as MobileCamera's preview.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class NativeMap {

    // HEBI's office in Pittsburgh [deg]
    static final double LATITUDE = 40.4406;
    static final double LONGITUDE = -79.9959;

    // The map, made on first use. On the FX thread
    static NativeViewHandle get() {
        if (handle == null) {
            handle = NativeViewHandle.of(create0(LATITUDE, LONGITUDE));
        }
        return handle;
    }

    // Moves the map back to the office, animated
    static void recenter() {
        center0(LATITUDE, LONGITUDE);
    }

    // The id of a new map around the point [deg], 0 on the desktop
    private static int create0(double latitudeDeg, double longitudeDeg) {
        return 0;
    }

    // Moves the map to the point [deg], nothing before the map is made
    private static void center0(double latitudeDeg, double longitudeDeg) {
    }

    private NativeMap() {
    }

    private static NativeViewHandle handle;

}

// see META-INF/mobile/native/android/sampler_maps.c and ios/sampler_maps.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(NativeMap.class)
final class NativeMapSubstitutions {

    @Substitute
    @CFunction("sampler_maps_create")
    private static native int create0(double latitudeDeg, double longitudeDeg);

    @Substitute
    @CFunction("sampler_maps_center")
    private static native void center0(double latitudeDeg, double longitudeDeg);

}
