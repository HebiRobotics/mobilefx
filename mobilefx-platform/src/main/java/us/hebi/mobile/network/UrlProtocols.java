package us.hebi.mobile.network;

import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Registers the http and https URL handlers, which the JDK looks up by name. Only images that reach this class include
 * them.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Reachable(memberAccess = MemberAccess.ALL_DECLARED_CONSTRUCTORS,
        classNames = {"sun.net.www.protocol.http.Handler", "sun.net.www.protocol.https.Handler"})
final class UrlProtocols {

    // The analysis can't fold away a write, so writing this field makes the class reachable
    static boolean enabled;

    private UrlProtocols() {
    }

}
