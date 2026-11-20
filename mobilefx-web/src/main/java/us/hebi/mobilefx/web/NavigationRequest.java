package us.hebi.mobilefx.web;

/**
 * NavigationRequest: a main-frame navigation of the page that the engine's navigation handler allows or denies. Not
 * in JavaFX
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class NavigationRequest {

    NavigationRequest(String url, boolean userGesture) {
        this.url = url;
        this.userGesture = userGesture;
    }

    /** The url the page navigates to */
    public String getUrl() {
        return url;
    }

    /** Whether the user started it, by a tap on a link or a form submit */
    public boolean isUserGesture() {
        return userGesture;
    }

    @Override
    public String toString() {
        return String.format("NavigationRequest [url = %s, userGesture = %s]", url, userGesture);
    }

    private final String url;
    private final boolean userGesture;

}
