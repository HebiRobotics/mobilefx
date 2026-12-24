package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * A navigation led to a file instead of a page. Nothing is downloaded, so the app can pass the url to
 * MobilePlatform.openUrl, which lets the browser download the file, or use an HTTP client. See
 * WebView.onDownloadProperty().
 * <p>
 * Similar to android.webkit.DownloadListener and to a WKNavigationResponse that WebKit cannot show.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebDownloadEvent extends Event {

    /** The supertype of all web download events */
    public static final EventType<WebDownloadEvent> ANY = new EventType<>(Event.ANY, "WEB_DOWNLOAD");

    /** The page navigated to a file */
    public static final EventType<WebDownloadEvent> DOWNLOAD = new EventType<>(ANY, "DOWNLOAD");

    WebDownloadEvent(Object source, EventType<WebDownloadEvent> type, String url, String contentType,
                            String suggestedName, long contentLength) {
        super(source, null, type);
        this.url = url;
        this.contentType = contentType;
        this.suggestedName = suggestedName;
        this.contentLength = contentLength;
    }

    public String getUrl() {
        return url;
    }

    /** The MIME type, null if unknown */
    public String getContentType() {
        return contentType;
    }

    /** The file name from the headers or the url, null if unknown */
    public String getSuggestedName() {
        return suggestedName;
    }

    /** The length in bytes, -1 if unknown */
    public long getContentLength() {
        return contentLength;
    }

    @Override
    public String toString() {
        return String.format("WebDownloadEvent [source = %s, eventType = %s, url = %s, contentType = %s, suggestedName = %s, contentLength = %d]",
                getSource(), getEventType(), getUrl(), getContentType(), getSuggestedName(), getContentLength());
    }

    private final String url;
    private final String contentType;
    private final String suggestedName;
    private final long contentLength;

}
