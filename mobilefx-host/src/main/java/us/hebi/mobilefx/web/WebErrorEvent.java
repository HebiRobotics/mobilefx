package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * An error of a WebView: LOAD_FAILED, HTTP_ERROR, or PROCESS_TERMINATED. It has a message, the url, and the HTTP
 * status. For LOAD_FAILED it also has the error code of the platform and the reason.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebErrorEvent extends Event {

    /** The supertype of all web error events */
    public static final EventType<WebErrorEvent> ANY = new EventType<>(Event.ANY, "WEB_ERROR");

    /** The main frame failed to load. The message comes from the platform. */
    public static final EventType<WebErrorEvent> LOAD_FAILED = new EventType<>(ANY, "LOAD_FAILED");

    /** The document in the main frame has an HTTP status of 400 or more */
    public static final EventType<WebErrorEvent> HTTP_ERROR = new EventType<>(ANY, "HTTP_ERROR");

    /** The web content process is gone together with the page */
    public static final EventType<WebErrorEvent> PROCESS_TERMINATED = new EventType<>(ANY, "PROCESS_TERMINATED");

    /** Why a load failed, as far as the code of the platform tells */
    public enum Reason {

        /** The host name was not found: Android ERROR_HOST_LOOKUP, iOS CannotFindHost and DNSLookupFailed */
        HOST_LOOKUP,

        /**
         * Android ERROR_CONNECT and ERROR_IO, iOS CannotConnectToHost, NetworkConnectionLost, and
         * NotConnectedToInternet
         */
        CONNECT,

        /** Android ERROR_TIMEOUT, iOS TimedOut */
        TIMEOUT,

        /** Android ERROR_FAILED_SSL_HANDSHAKE and SslError, iOS SecureConnectionFailed and the certificate errors */
        CERTIFICATE,

        /** Android ERROR_BAD_URL and ERROR_UNSUPPORTED_SCHEME, iOS BadURL and UnsupportedURL */
        BAD_URL,

        /** Any other code, and every HTTP_ERROR and PROCESS_TERMINATED */
        OTHER

    }

    WebErrorEvent(Object source, EventType<WebErrorEvent> type, String message, String url, int statusCode) {
        this(source, type, message, url, statusCode, 0, Reason.OTHER);
    }

    WebErrorEvent(Object source, EventType<WebErrorEvent> type, String message, String url, int statusCode,
            int errorCode, Reason reason) {
        super(source, null, type);
        this.message = message;
        this.url = url;
        this.statusCode = statusCode;
        this.errorCode = errorCode;
        this.reason = reason;
    }

    public String getMessage() {
        return message;
    }

    /** The url of the document. For PROCESS_TERMINATED it is the url of the view. */
    public String getUrl() {
        return url;
    }

    /** The HTTP status for HTTP_ERROR, otherwise 0 */
    public int getStatusCode() {
        return statusCode;
    }

    /**
     * The error code of the platform for LOAD_FAILED, otherwise 0. On Android this is WebViewClient.ERROR_* or
     * SslError.SSL_*, and on iOS the code of the NSError.
     */
    public int getErrorCode() {
        return errorCode;
    }

    /** The reason for LOAD_FAILED, otherwise OTHER */
    public Reason getReason() {
        return reason;
    }

    // the domains of the codes: WebResourceError and SslError on Android, NSURLErrorDomain and any other on iOS
    static final int ANDROID = 0;
    static final int ANDROID_SSL = 1;
    static final int IOS_URL = 2;
    static final int IOS_OTHER = 3;

    static Reason toReason(int domain, int code) {
        switch (domain) {
            case ANDROID:
                switch (code) {
                    case -2: // ERROR_HOST_LOOKUP
                        return Reason.HOST_LOOKUP;
                    case -6: // ERROR_CONNECT
                    case -7: // ERROR_IO
                        return Reason.CONNECT;
                    case -8: // ERROR_TIMEOUT
                        return Reason.TIMEOUT;
                    case -11: // ERROR_FAILED_SSL_HANDSHAKE
                        return Reason.CERTIFICATE;
                    case -10: // ERROR_UNSUPPORTED_SCHEME
                    case -12: // ERROR_BAD_URL
                        return Reason.BAD_URL;
                    default:
                        return Reason.OTHER;
                }
            case ANDROID_SSL:
                return Reason.CERTIFICATE;
            case IOS_URL:
                switch (code) {
                    case -1003: // NSURLErrorCannotFindHost
                    case -1006: // NSURLErrorDNSLookupFailed
                        return Reason.HOST_LOOKUP;
                    case -1004: // NSURLErrorCannotConnectToHost
                    case -1005: // NSURLErrorNetworkConnectionLost
                    case -1009: // NSURLErrorNotConnectedToInternet
                        return Reason.CONNECT;
                    case -1001: // NSURLErrorTimedOut
                        return Reason.TIMEOUT;
                    case -1200: // NSURLErrorSecureConnectionFailed
                    case -1201: // NSURLErrorServerCertificateHasBadDate
                    case -1202: // NSURLErrorServerCertificateUntrusted
                    case -1203: // NSURLErrorServerCertificateHasUnknownRoot
                    case -1204: // NSURLErrorServerCertificateNotYetValid
                    case -1205: // NSURLErrorClientCertificateRejected
                    case -1206: // NSURLErrorClientCertificateRequired
                        return Reason.CERTIFICATE;
                    case -1000: // NSURLErrorBadURL
                    case -1002: // NSURLErrorUnsupportedURL
                        return Reason.BAD_URL;
                    default:
                        return Reason.OTHER;
                }
            default:
                return Reason.OTHER;
        }
    }

    @Override
    public String toString() {
        return String.format("WebErrorEvent [source = %s, eventType = %s, message = %s, url = %s, statusCode = %d, "
                        + "errorCode = %d, reason = %s]",
                getSource(), getEventType(), getMessage(), getUrl(), getStatusCode(), getErrorCode(), getReason());
    }

    private final String message;
    private final String url;
    private final int statusCode;
    private final int errorCode;
    private final Reason reason;

}
