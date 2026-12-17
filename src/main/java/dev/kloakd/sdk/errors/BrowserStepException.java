package dev.kloakd.sdk.errors;

import java.util.Map;

/**
 * A browser-session step the browser could not do ({@code ok: false}): the
 * element was not there, a page refused, a robots.txt stop.
 * {@link #getPage()} is the look after it, when the API sent one.
 */
public class BrowserStepException extends KloakdException {
    private final Map<String, Object> page;

    public BrowserStepException(String message, String code, Map<String, Object> page) {
        super(0, message, code);
        this.page = page == null ? Map.of() : page;
    }

    /** The page as the browser saw it after the step (may be empty). */
    public Map<String, Object> getPage() {
        return page;
    }
}
