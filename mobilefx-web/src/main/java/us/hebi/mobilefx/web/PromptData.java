package us.hebi.mobilefx.web;

/**
 * PromptData: the message and default value of the page's prompt call, after JavaFX's PromptData
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class PromptData {

    public PromptData(String message, String defaultValue) {
        this.message = message;
        this.defaultValue = defaultValue;
    }

    public String getMessage() {
        return message;
    }

    public String getDefaultValue() {
        return defaultValue;
    }

    @Override
    public String toString() {
        return String.format("PromptData [message = %s, defaultValue = %s]", message, defaultValue);
    }

    private final String message;
    private final String defaultValue;

}
