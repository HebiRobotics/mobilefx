package us.hebi.mobilefx.sampler.apps.maps;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.geometry.Insets;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.NativeViewHandle;

/**
 * The platform's map at HEBI's office, MapKit's on iOS and Google's on Android, a plain surface there without Play
 * services or an API key.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class NativeMap {

    // HEBI's office at 3577 Bigelow Blvd, Pittsburgh (Census geocoder) [deg]
    static final double LATITUDE = 40.4589;
    static final double LONGITUDE = -79.9584;

    // the map's types, MapKit's configurations and Google's MAP_TYPE_NORMAL, SATELLITE and HYBRID
    static final int STANDARD = 0;
    static final int SATELLITE = 1;
    static final int HYBRID = 2;

    // A new map at the office, light or dark until the handle's first appearance, which its owner closes
    static NativeViewHandle create(boolean dark) {
        var map = NativeViewHandle.of(create0(LATITUDE, LONGITUDE, dark ? 1 : 0));
        map.setOnAppearance(appearance -> setDark(map, appearance == MobilePlatform.Appearance.DARK));
        return map;
    }

    // Moves the map to the point [deg], animated, nothing once it is closed
    static void center(NativeViewHandle map, double latitudeDeg, double longitudeDeg) {
        int id = map.getId();
        if (id != 0) {
            center0(id, latitudeDeg, longitudeDeg);
        }
    }

    // Shows the map as the type, nothing once it is closed
    static void setType(NativeViewHandle map, int type) {
        int id = map.getId();
        if (id != 0) {
            setType0(id, type);
        }
    }

    // Shows the map light or dark, nothing once it is closed
    static void setDark(NativeViewHandle map, boolean dark) {
        int id = map.getId();
        if (id != 0) {
            setDark0(id, dark ? 1 : 0);
        }
    }

    // Shows the user's location as the platform's dot, nothing once it is closed. Only once the location is permitted
    static void showUserLocation(NativeViewHandle map) {
        int id = map.getId();
        if (id != 0) {
            showUserLocation0(id);
        }
    }

    // Keeps the map's logo, attribution and controls inside the insets [scene px], nothing once it is closed. MapKit's
    // map keeps them in its window's safe area itself
    static void setPadding(NativeViewHandle map, Insets insets) {
        int id = map.getId();
        if (id != 0) {
            setPadding0(id, insets.getTop(), insets.getRight(), insets.getBottom(), insets.getLeft());
        }
    }

    // The id of a new map around the point [deg], dark for 1, 0 on the desktop
    private static int create0(double latitudeDeg, double longitudeDeg, int dark) {
        return 0;
    }

    // Moves the map of the id to the point [deg]
    private static void center0(int id, double latitudeDeg, double longitudeDeg) {
    }

    // Shows the map of the id as the type
    private static void setType0(int id, int type) {
    }

    // Shows the map of the id dark for 1, else light
    private static void setDark0(int id, int dark) {
    }

    // Shows the user's location on the map of the id
    private static void showUserLocation0(int id) {
    }

    // Pads Google's map of the id by the insets [scene px], nothing on iOS
    private static void setPadding0(int id, double top, double right, double bottom, double left) {
    }

    private NativeMap() {
    }

}

// see META-INF/mobile/native/android/sampler_maps.c and ios/sampler_maps.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(NativeMap.class)
final class NativeMapSubstitutions {

    @Substitute
    @CFunction("sampler_maps_create")
    private static native int create0(double latitudeDeg, double longitudeDeg, int dark);

    @Substitute
    @CFunction("sampler_maps_center")
    private static native void center0(int id, double latitudeDeg, double longitudeDeg);

    @Substitute
    @CFunction("sampler_maps_set_type")
    private static native void setType0(int id, int type);

    @Substitute
    @CFunction("sampler_maps_set_dark")
    private static native void setDark0(int id, int dark);

    @Substitute
    @CFunction("sampler_maps_show_user_location")
    private static native void showUserLocation0(int id);

}

// see META-INF/mobile/native/android/sampler_maps.c
@Platforms(Platform.ANDROID.class)
@TargetClass(NativeMap.class)
final class NativeMapAndroid {

    @Substitute
    @CFunction("sampler_maps_set_padding")
    private static native void setPadding0(int id, double top, double right, double bottom, double left);

}
