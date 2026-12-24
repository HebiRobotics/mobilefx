package us.hebi.mobilefx.web;

/**
 * A navigation of the page in the main frame, which the navigation handler of the WebView allows or denies
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebNavigationRequest {

    WebNavigationRequest(String url, boolean userGesture) {
        this.url = url;
        this.userGesture = userGesture;
    }

    /** The url that the page navigates to */
    public String getUrl() {
        return url;
    }

    /** Whether the user started the navigation by tapping on a link or submitting a form */
    public boolean isUserGesture() {
        return userGesture;
    }

    @Override
    public String toString() {
        return String.format("WebNavigationRequest [url = %s, userGesture = %s]", url, userGesture);
    }

    private final String url;
    private final boolean userGesture;

}
