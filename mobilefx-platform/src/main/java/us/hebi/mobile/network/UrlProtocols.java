package us.hebi.mobile.network;

import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The http and https URL handlers, which the JDK looks up by name, in an image that reaches this class
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Reachable(memberAccess = MemberAccess.ALL_DECLARED_CONSTRUCTORS,
        classNames = {"sun.net.www.protocol.http.Handler", "sun.net.www.protocol.https.Handler"})
final class UrlProtocols {

    // a write, which the analysis cannot fold away, makes the class reachable
    static boolean enabled;

    private UrlProtocols() {
    }

}
