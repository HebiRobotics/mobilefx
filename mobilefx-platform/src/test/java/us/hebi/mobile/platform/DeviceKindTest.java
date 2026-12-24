package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobilePlatform.DeviceKind;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The kind of device comes from the name that the host reports. On Android a tablet has a smallest width of at least
 * 600 dp, like in Compose.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public class DeviceKindTest {

    @Test
    public void byTheHostsName() {
        assertEquals(DeviceKind.PHONE, MobilePlatform.computeDeviceKind("iPhone", 1179, 2556, 3));
        assertEquals(DeviceKind.TABLET, MobilePlatform.computeDeviceKind("iPad", 1640, 2360, 2));
        assertNull(MobilePlatform.computeDeviceKind(null, 0, 0, 0), "the desktop");
    }

    @Test
    public void androidBySmallestWidth() {
        assertEquals(DeviceKind.PHONE, MobilePlatform.computeDeviceKind("Android", 1080, 2400, 2.625), "Galaxy S20, 411 dp");
        assertEquals(DeviceKind.PHONE, MobilePlatform.computeDeviceKind("Android", 2400, 1080, 2.625), "also in landscape");
        assertEquals(DeviceKind.TABLET, MobilePlatform.computeDeviceKind("Android", 1200, 1920, 2), "600 dp");
        assertEquals(DeviceKind.PHONE, MobilePlatform.computeDeviceKind("Android", 1198, 1920, 2), "599 dp");
        assertEquals(DeviceKind.PHONE, MobilePlatform.computeDeviceKind("Android", 0, 0, 0), "before the first report");
    }

}
