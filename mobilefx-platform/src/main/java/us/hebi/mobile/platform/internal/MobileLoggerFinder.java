package us.hebi.mobile.platform.internal;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Provides the loggers for logcat on Android and os_log on iOS. MobileLinkFeature replaces the finder of the JDK with
 * this one in phone images. A JVM keeps the default.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
final class MobileLoggerFinder extends System.LoggerFinder {

    @Override
    public System.Logger getLogger(String name, Module module) {
        return loggers.computeIfAbsent(name, MobileLogger::new);
    }

    // One logger per name, since each one holds a log of the OS that is never released
    private final Map<String, MobileLogger> loggers = new ConcurrentHashMap<>();

}
