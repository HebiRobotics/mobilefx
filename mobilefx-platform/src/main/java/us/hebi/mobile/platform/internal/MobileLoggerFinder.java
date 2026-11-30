package us.hebi.mobile.platform.internal;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * System.Logger in logcat on Android and in os_log on iOS. MobileLinkFeature puts it in place of the
 * JDK's finder in phone images only, a JVM keeps the JDK's.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
final class MobileLoggerFinder extends System.LoggerFinder {

    @Override
    public System.Logger getLogger(String name, Module module) {
        return loggers.computeIfAbsent(name, MobileLogger::new);
    }

    // One per name, each holds the OS's log for good
    private final Map<String, MobileLogger> loggers = new ConcurrentHashMap<>();

}
