package us.hebi.mobilefx.web;

import us.hebi.mobile.platform.PermissionStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Converts the kinds of a permission request from the bits of the native code and to the permission names of Android
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
final class WebPermissions {

    static final String COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION";

    // 1 camera, 2 microphone, 4 location, other bits ignored
    static Set<WebPermission> toPermissions(int mask) {
        var kinds = EnumSet.noneOf(WebPermission.class);
        for (WebPermission kind : WebPermission.values()) {
            if ((mask & (1 << kind.ordinal())) != 0) {
                kinds.add(kind);
            }
        }
        return Collections.unmodifiableSet(kinds);
    }

    // the Android runtime permissions behind the kinds
    static String[] toAndroidNames(Set<WebPermission> kinds) {
        List<String> names = new ArrayList<>();
        for (WebPermission kind : kinds) {
            switch (kind) {
                case CAMERA -> names.add("android.permission.CAMERA");
                case MICROPHONE -> names.add("android.permission.RECORD_AUDIO");
                case LOCATION -> {
                    names.add("android.permission.ACCESS_FINE_LOCATION");
                    names.add(COARSE_LOCATION);
                }
            }
        }
        return names.toArray(String[]::new);
    }

    // whether all are granted. A location request also accepts the approximate location, the same as MobileLocation
    static boolean isGranted(PermissionStatus all, PermissionStatus coarse, Set<WebPermission> kinds) {
        return all.isGranted()
                || kinds.equals(EnumSet.of(WebPermission.LOCATION)) && coarse.isGranted();
    }

    private WebPermissions() {
    }

}
