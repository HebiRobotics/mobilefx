package us.hebi.mobilefx.web;

import us.hebi.mobile.platform.PermissionStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The kinds of a permission request as the natives send them and as Android calls them
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
final class WebPermissions {

    static final String COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION";

    // 1 camera, 2 microphone, 4 location, other bits ignored
    static Set<WebPermission> kindsOf(int mask) {
        var kinds = EnumSet.noneOf(WebPermission.class);
        for (WebPermission kind : WebPermission.values()) {
            if ((mask & (1 << kind.ordinal())) != 0) {
                kinds.add(kind);
            }
        }
        return Collections.unmodifiableSet(kinds);
    }

    // the Android runtime permissions behind the kinds
    static String[] androidNames(Set<WebPermission> kinds) {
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

    // all of them granted, or a location request with the approximate location, as MobileLocation counts it
    static boolean granted(PermissionStatus all, PermissionStatus coarse, Set<WebPermission> kinds) {
        return all == PermissionStatus.GRANTED
                || kinds.equals(EnumSet.of(WebPermission.LOCATION)) && coarse == PermissionStatus.GRANTED;
    }

    private WebPermissions() {
    }

}
