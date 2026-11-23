package dev.kloakd.sdk.errors;

/**
 * A 202's {@code poll_url} is not on the configured base URL's origin. The
 * poll carries the API key, so the SDK does not follow it and sends nothing
 * there (GAP-SEC-37). A relative {@code poll_url} (what the API sends) is
 * always followed on the base URL. The code is {@code poll_url_refused}.
 */
public class PollUrlRefusedException extends KloakdException {
    private final String pollUrl;
    private final String allowedOrigin;

    public PollUrlRefusedException(String pollUrl, String allowedOrigin) {
        super(0, "Refusing to poll " + pollUrl + ": not on " + allowedOrigin, "poll_url_refused");
        this.pollUrl = pollUrl;
        this.allowedOrigin = allowedOrigin;
    }

    /** The {@code poll_url} the API answered with. */
    public String getPollUrl() {
        return pollUrl;
    }

    /** The configured base URL's origin, the only one a poll goes to. */
    public String getAllowedOrigin() {
        return allowedOrigin;
    }
}
