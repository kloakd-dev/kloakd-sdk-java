package dev.kloakd.sdk.errors;

/**
 * Thrown for HTTP 503 {@code crawler_task_not_run}: {@code fetchyr().authenticate},
 * {@code detectForms} or {@code fillForm} did not run to its end on a crawler
 * (kobe-scraper modules/fetchyr/router.py {@code _not_run}). The message is
 * the API's {@code detail.message}. Not retried (a {@code POST}).
 */
public class CrawlerTaskNotRunException extends ApiException {
    /** The error code the API sends. */
    public static final String CODE = "crawler_task_not_run";

    private final String reason;

    /**
     * @param message the API's {@code detail.message}
     * @param reason  the API's {@code detail.reason}, or null
     */
    public CrawlerTaskNotRunException(String message, String reason) {
        super(503, message, CODE);
        this.reason = reason;
    }

    /**
     * The API's {@code detail.reason}: {@code no_crawler_free} (try again
     * shortly), {@code episode_overran}, {@code episode_task_failed} or
     * {@code not_run}; null when it sent none.
     */
    public String getReason() { return reason; }
}
