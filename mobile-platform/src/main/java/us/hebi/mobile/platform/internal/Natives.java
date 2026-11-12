package us.hebi.mobile.platform.internal;

import us.hebi.mobile.platform.MobilePlatform;

/**
 * Plain-Java stubs of the services' natives
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public final class Natives {

    /**
     * First line of a native's plain-Java stub: throws on a phone, whose image should have linked the native
     */
    public static void missing() {
        if (MobilePlatform.isAndroid() || MobilePlatform.isIos()) {
            throw new IllegalStateException("native not linked");
        }
    }

    // True in a phone's image, where a C string can be made
    static boolean inImage() {
        return MobilePlatform.isAndroid() || MobilePlatform.isIos();
    }

    private Natives() {
    }

}
