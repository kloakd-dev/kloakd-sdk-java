package dev.kloakd.sdk.modules;

import dev.kloakd.sdk.errors.JobFailedException;
import dev.kloakd.sdk.errors.JobTimeoutException;
import dev.kloakd.sdk.errors.KloakdException;
import dev.kloakd.sdk.http.HttpTransport;
import dev.kloakd.sdk.models.*;

import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.stream.Stream;

import static dev.kloakd.sdk.modules.EvadrNamespace.*;

/** Site Mapping and Discovery module. Access via {@code client.webgrph()}. */
public final class WebgrphNamespace {

    /** Default interval between crawl status polls. */
    public static final Duration DEFAULT_POLL_INTERVAL = Duration.ofSeconds(3);
    /** Default limit on waiting for a crawl. */
    public static final Duration DEFAULT_POLL_TIMEOUT = Duration.ofMinutes(60);
    /** The status of a crawl paused because the organisation's quota ran out. */
    public static final String HELD_QUOTA = "held_quota";
    /**
     * The {@code partial_reason} of a job that reached its {@code max_data_mb}: it
     * started no new page, finished those in flight and ended partial. Continue
     * it with a higher {@link CrawlContinueOptions#maxDataMb()}.
     */
    public static final String DATA_LIMIT = "data_limit";

    private final HttpTransport t;

    public WebgrphNamespace(HttpTransport t) { this.t = t; }

    /**
     * Start a site crawl; it answers at once (HTTP 202) with its crawl ID.
     * Follow it with {@link #waitForCrawl(String)}, {@link #getCrawlStatus},
     * {@link #crawlEvents} or use {@link #crawl}. A limit of 0 is not sent:
     * the API applies the plan's default. The result's {@code status} is
     * null: the answer has none.
     */
    public CrawlResult startCrawl(String url, int maxDepth, int maxPages,
            boolean includeExternalLinks, String sessionArtifactId) {
        return startCrawl(url, CrawlOptions.builder().maxDepth(maxDepth).maxPages(maxPages)
                .includeExternalLinks(includeExternalLinks).sessionArtifactId(sessionArtifactId).buildAsSet());
    }

    /**
     * Start a site crawl ({@code POST webgrph/crawl}) with these options:
     * limits of 0 are not sent; {@code scope}, {@code budget} and
     * {@code captureMode} are sent when set. ({@code extractSchema} is not used here.)
     * The cost-control options ({@code includeResources}, {@code maxDataMb},
     * {@code estimateId}, {@code costAcknowledged}, {@code urls},
     * {@code includePaths}) are sent when set ({@code costAcknowledged} only when true).
     *
     * {@code robotsAcknowledgedHosts} is sent when set: it lets the start page and every
     * page of the crawl on those hosts past their robots.txt.
     *
     * @throws dev.kloakd.sdk.errors.CostAcknowledgementRequiredException 409: a dashboard session
     *         started a job whose estimate requires consent without acknowledging it
     * @throws dev.kloakd.sdk.errors.RobotsDisallowedException 409: the start page's robots.txt stops it
     */
    public CrawlResult startCrawl(String url, CrawlOptions o) {
        var m = t.post("webgrph/crawl", crawlBody(url, o));
        // CrawlResponse has no status (kobe-scraper modules/webgrph/router.py)
        return new CrawlResult(bool(m, "success"), str(m, "crawl_id"), str(m, "url"), null,
                integer(m, "total_pages"), integer(m, "max_depth_reached"), List.of(), 0,
                nestedArtifactId(m), str(m, "error"));
    }

    private static HashMap<String, Object> crawlBody(String url, CrawlOptions o) {
        var body = estimateBody(url, o);
        // cost-control contract of 15 Nov 2026: sent only when set
        if (o.maxDataMb() != null) body.put("max_data_mb", o.maxDataMb());
        if (o.estimateId() != null) body.put("estimate_id", o.estimateId());
        if (o.costAcknowledged()) body.put("cost_acknowledged", true);
        if (o.urls() != null) body.put("urls", o.urls());
        if (o.includePaths() != null) body.put("include_paths", o.includePaths());
        return body;
    }

    /**
     * The job body without the fields an estimate does not take: of the cost-control
     * fields only {@code include_resources}; {@code capture_mode} is sent when set (the
     * estimate takes the job's body; {@code visual} locks images and stylesheets on).
     */
    private static HashMap<String, Object> estimateBody(String url, CrawlOptions o) {
        var body = new HashMap<String, Object>();
        body.put("url", url);
        if (o.maxDepth() > 0) body.put("max_depth", o.maxDepth());
        if (o.maxPages() > 0) body.put("max_pages", o.maxPages());
        if (o.includeExternalLinks()) body.put("include_external_links", true);
        if (o.sessionArtifactId() != null) body.put("session_artifact_id", o.sessionArtifactId());
        if (o.scope() != null) body.put("scope", o.scope());
        if (o.budget() != null) body.put("budget", o.budget());
        if (o.captureMode() != null) body.put("capture_mode", o.captureMode());
        if (o.includeResources() != null) body.put("include_resources", o.includeResources());
        HttpTransport.putAcknowledgedHosts(body, o.robotsAcknowledgedHosts());
        return body;
    }

    public CrawlResult crawl(String url) {
        return crawl(url, 0, 0, false, null);
    }

    public CrawlResult crawl(String url, int maxDepth, int maxPages,
            boolean includeExternalLinks, String sessionArtifactId) {
        return crawl(url, maxDepth, maxPages, includeExternalLinks, sessionArtifactId,
                DEFAULT_POLL_INTERVAL, DEFAULT_POLL_TIMEOUT);
    }

    public CrawlResult crawl(String url, int maxDepth, int maxPages, boolean includeExternalLinks,
            String sessionArtifactId, Duration pollInterval, Duration pollTimeout) {
        return crawl(url, CrawlOptions.builder().maxDepth(maxDepth).maxPages(maxPages)
                .includeExternalLinks(includeExternalLinks).sessionArtifactId(sessionArtifactId).buildAsSet(),
                pollInterval, pollTimeout);
    }

    public CrawlResult crawl(String url, CrawlOptions options) {
        return crawl(url, options, DEFAULT_POLL_INTERVAL, DEFAULT_POLL_TIMEOUT);
    }

    /**
     * Start a crawl, wait for it to finish (crawls run asynchronously), and
     * return every fetched page, read by cursor from
     * {@code webgrph/crawl/{id}/pages}.
     *
     * <p>The wait also ends when the crawl is held ({@code status}
     * {@code held_quota}): the result then has {@link CrawlResult#held()}
     * true, {@code success} false, no pages, {@code error} null and the
     * API's text in {@code message}. A held crawl is paused, not failed: the
     * organisation's quota ran out. It resumes by itself on the same id when
     * quota returns (an upgrade, a top-up or a new billing period), so call
     * {@link #waitForCrawl(String)} with its id again later. After 30 days
     * held it ends {@code failed} with error code {@code held_quota_expired}.
     *
     * <p>A crawl that stopped early has {@link CrawlResult#isPartial()} true
     * and a {@code partialReason}; when {@code resumable} is true,
     * {@link #continueCrawl} goes on with the pages it did not fetch.
     *
     * @throws JobTimeoutException still running after {@code pollTimeout} (code
     *         {@code crawl_timeout}; {@link JobTimeoutException#getJobId()} is the crawl id)
     */
    public CrawlResult crawl(String url, CrawlOptions options, Duration pollInterval, Duration pollTimeout) {
        var started = startCrawl(url, options);
        if (started.crawlId() == null) return started;
        return waitForCrawl(started.crawlId(), url, pollInterval, pollTimeout, false);
    }

    /** {@link #waitForCrawl(String, Duration, Duration)} with the default interval (3 s) and limit (60 min). */
    public CrawlResult waitForCrawl(String crawlId) {
        return waitForCrawl(crawlId, null, DEFAULT_POLL_INTERVAL, DEFAULT_POLL_TIMEOUT, false);
    }

    /**
     * Wait for a started crawl (by id) and return its pages. Use it after a
     * {@link JobTimeoutException}, after a held crawl (see
     * {@link #crawl(String, CrawlOptions, Duration, Duration)}) and after
     * {@link #continueCrawl}. The result's {@code url} is null: the crawl's
     * status does not hold it.
     */
    public CrawlResult waitForCrawl(String crawlId, Duration pollInterval, Duration pollTimeout) {
        return waitForCrawl(crawlId, null, pollInterval, pollTimeout, false);
    }

    /**
     * {@link #waitForCrawl(String, Duration, Duration)}; with {@code includeGrouping}
     * the pages also hold the hierarchy's grouping folders
     * ({@link #getCrawlPages(String, String, int, boolean)}).
     */
    public CrawlResult waitForCrawl(String crawlId, Duration pollInterval, Duration pollTimeout, boolean includeGrouping) {
        return waitForCrawl(crawlId, null, pollInterval, pollTimeout, includeGrouping);
    }

    private CrawlResult waitForCrawl(String crawlId, String url, Duration pollInterval, Duration pollTimeout,
            boolean includeGrouping) {
        long deadline = System.nanoTime() + pollTimeout.toNanos();
        Map<String, Object> status;
        while (true) {
            status = getCrawlStatus(crawlId);
            String state = str(status, "status");
            if ("completed".equals(state) || "failed".equals(state) || "cancelled".equals(state)
                    || HELD_QUOTA.equals(state)) break;
            if (System.nanoTime() > deadline) {
                throw new JobTimeoutException("crawl " + crawlId + " still " + state
                        + " after " + pollTimeout, crawlId, "crawl_timeout");
            }
            try {
                Thread.sleep(pollInterval.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new KloakdException(0, "Interrupted while waiting for crawl " + crawlId);
            }
        }
        String state = str(status, "status");
        var pages = new ArrayList<PageNode>();
        int total = 0;
        if ("completed".equals(state)) {
            String cursor = null;
            do {
                var page = getCrawlPages(crawlId, cursor, 500, includeGrouping);
                for (var node : mapList(page, "nodes")) pages.add(parsePageNode(node));
                total = integer(page, "total");
                cursor = str(page, "next_cursor");
            } while (cursor != null && !cursor.isEmpty());
        }
        boolean held = HELD_QUOTA.equals(state);
        // CrawlStatusResponse has no url; a held crawl's message is not an error
        return new CrawlResult("completed".equals(state), crawlId, url, state,
                integer(status, "total_pages"), integer(status, "max_depth_reached"),
                Collections.unmodifiableList(pages), total, str(status, "artifact_id"),
                held ? null : str(status, "error"),
                optBool(status, "is_partial"), str(status, "partial_reason"), optBool(status, "resumable"),
                optInt(status, "pages_discovered"), optInt(status, "pages_fetched"),
                optInt(status, "pages_unfetched"), str(status, "error_code"), str(status, "message"), held,
                optInt(status, "time_budget_s"), optDbl(status, "elapsed_s"), optDbl(status, "est_remaining_s"),
                optDbl(status, "data_used_mb"), optDbl(status, "max_data_mb"),
                CrawlDataUse.from(status).includeResources(),
                ResourceCounts.from(status).resourceBytes(), ResourceCounts.from(status).blockedRequests());
    }

    private static Double optDbl(Map<String, Object> m, String key) {
        return m.get(key) instanceof Number n ? n.doubleValue() : null;
    }

    /**
     * Go on with a crawl that ended before fetching every page it found
     * ({@code POST webgrph/crawl/{crawl_id}/continue}, no body; HTTP 202).
     * Only for an ended crawl whose {@link CrawlResult#resumable()} is true;
     * the crawl keeps its id, so wait for it again with
     * {@link #waitForCrawl(String)}. The quota checks of a new crawl apply.
     *
     * <p>Pages already fetched are not fetched again. Pages an earlier part
     * asked for and did not get ({@link PageNode#fetchStatus()}
     * {@code unfetched}) are asked for again, within {@code max_depth}, and
     * each attempt uses data like any other fetch; a page the site answered
     * 404 or 410, one robots.txt stopped, files and API endpoints are not.
     *
     * @throws dev.kloakd.sdk.errors.ApiException 409: the crawl cannot be continued (it is not
     *         resumable, has not ended, or its id is unknown) or is already continuing
     */
    public CrawlContinueResult continueCrawl(String crawlId) {
        return continueCrawl(crawlId, null);
    }

    /**
     * {@link #continueCrawl(String)} with new limits
     * ({@code POST webgrph/crawl/{crawl_id}/continue} with
     * {@code {"max_pages"?, "max_depth"?, "max_data_mb"?}}). With null or empty options no
     * body is sent and the call is exactly {@link #continueCrawl(String)}.
     * The API clamps the new limits to the plan and only lets them rise. A
     * crawl that stopped at {@code max_pages} can be continued when a larger
     * {@code maxPages} is given, and one that stopped at its data limit
     * ({@link #DATA_LIMIT}) when a larger {@code maxDataMb} is given. Check the cost first with
     * {@link #estimateCrawl(String, CrawlOptions)}.
     *
     * @throws dev.kloakd.sdk.errors.ApiException 422 {@code continue_cannot_lower}: a limit is lower
     *         than the crawl's; 409: the crawl cannot be continued with these options
     */
    public CrawlContinueResult continueCrawl(String crawlId, CrawlContinueOptions options) {
        var m = t.post("webgrph/crawl/" + seg(crawlId) + "/continue", options == null ? null : options.toBody());
        return new CrawlContinueResult(bool(m, "success"), str(m, "crawl_id"), str(m, "status"));
    }

    // ── Estimate before starting ──────────────────────────────────────────────

    /** {@link #estimateCrawl(String, CrawlOptions)} with the plan's limits. */
    public CrawlEstimate estimateCrawl(String url) {
        return estimateCrawl(url, null);
    }

    /** {@link #estimateCrawl(String, CrawlOptions)} with these limits (0 is not sent: the plan's default). */
    public CrawlEstimate estimateCrawl(String url, int maxDepth, int maxPages) {
        return estimateCrawl(url, CrawlOptions.builder().maxDepth(maxDepth).maxPages(maxPages).buildAsSet());
    }

    /**
     * What a crawl with these options would do, before starting it
     * ({@code POST webgrph/crawl/estimate}): the depth and page limit after
     * clamping to the plan, the pages the site seems to have, the pages to
     * fetch, a duration range, the GB it would use against what remains, a
     * warning and an explanation. The body is the one
     * {@link #startCrawl(String, CrawlOptions)} sends, so pass the same
     * options to start it. Not metered: it uses no quota and no work slot.
     * A crawl maps the site's pages and links; crawl-extract also returns
     * the items on each page as rows.
     *
     * <p>Of the cost-control options only {@code includeResources} is sent
     * (with {@code captureMode} when set: {@code visual} locks images and
     * stylesheets on, listed in {@code includeResourcesLocked()}, and
     * {@code includeResources()} is then the effective set):
     * the estimate's {@code data()} gives the MB per page and for the job
     * (typical and high), what loading every extra would add and what leaving
     * each out saves; {@code shareOfRemaining()}, {@code risks()},
     * {@code suggestedMaxDataMb()} and {@code estimateId()} come with it. When
     * {@code consentRequired()} is true, start the job with
     * {@code CrawlOptions.builder().acknowledge(estimate)} (a dashboard session
     * is refused 409 {@code cost_acknowledgement_required} without it; API keys
     * are not refused).
     */
    public CrawlEstimate estimateCrawl(String url, CrawlOptions options) {
        var body = estimateBody(url, options != null ? options : CrawlOptions.builder().buildAsSet());
        return CrawlEstimate.from(t.post("webgrph/crawl/estimate", body));
    }

    // ── Map first ────────────────────────────────────────────────────────────

    /** {@link #mapSite(String, Integer)} with the API's default {@code max_urls}. */
    public SiteMap mapSite(String url) {
        return mapSite(url, null);
    }

    /**
     * The site's pages as a tree by path, before choosing what to crawl
     * ({@code POST webgrph/map}, body {@code {"url", "max_urls"?}}; cost-control
     * contract of 15 Nov 2026, section 5). It reads robots.txt, the sitemaps
     * and the start page's links through an exit and fetches no other page.
     * Metered like a crawl and needs the same entitlement. Then crawl the
     * chosen branches with {@code CrawlOptions.includePaths} or single pages
     * with {@code CrawlOptions.urls}.
     *
     * @param maxUrls the most URLs to list, or null for the API's default
     */
    public SiteMap mapSite(String url, Integer maxUrls) {
        return mapSite(url, maxUrls, null);
    }

    /**
     * {@link #mapSite(String, Integer)} with the hosts whose robots.txt stop you acknowledge
     * ({@code robots_acknowledged_hosts}; null or empty is not sent).
     *
     * @throws dev.kloakd.sdk.errors.RobotsDisallowedException 409: the site's robots.txt stops it
     */
    public SiteMap mapSite(String url, Integer maxUrls, List<String> robotsAcknowledgedHosts) {
        var body = new HashMap<String, Object>();
        body.put("url", url);
        if (maxUrls != null) body.put("max_urls", maxUrls);
        HttpTransport.putAcknowledgedHosts(body, robotsAcknowledgedHosts);
        return SiteMap.from(t.post("webgrph/map", body));
    }

    /**
     * {@link #crawl}, returning only the pages. The list is empty when the
     * crawl did not complete, including when it is held for quota; use
     * {@link #crawl} to see which.
     */
    public List<PageNode> crawlAll(String url, int maxDepth, int maxPages) {
        return crawl(url, maxDepth, maxPages, false, null).pages();
    }

    public Stream<PipelineEvent> crawlStream(String url) {
        return crawlStream(url, 0, 0, null);
    }

    public Stream<PipelineEvent> crawlStream(String url, int maxDepth, int maxPages, String sessionArtifactId) {
        return crawlStream(url, CrawlOptions.builder().maxDepth(maxDepth).maxPages(maxPages)
                .sessionArtifactId(sessionArtifactId).buildAsSet());
    }

    /**
     * Start a crawl and stream its pipeline events as they arrive
     * ({@code GET webgrph/crawl/{id}/events}): {@code pipeline_step} events,
     * then {@code pipeline_complete} (or {@code pipeline_error}).
     */
    public Stream<PipelineEvent> crawlStream(String url, CrawlOptions options) {
        var started = startCrawl(url, options);
        return crawlEvents(started.crawlId()).map(EvadrNamespace::parsePipelineEvent);
    }

    // ── Crawl follow-up ───────────────────────────────────────────────────────

    public Map<String, Object> getCrawlStatus(String crawlId) { return t.get("webgrph/crawl/" + seg(crawlId), null); }

    /** Stream a crawl's events (SSE); close the stream to stop. */
    public Stream<Map<String, Object>> crawlEvents(String crawlId) {
        return t.getStream("webgrph/crawl/" + seg(crawlId) + "/events", null);
    }

    /** Most pages one {@link #getCrawlPages} call returns ({@code limit}). */
    public static final int MAX_PAGES_LIMIT = 1000;

    /**
     * One page of a crawl's fetched pages ({@code GET webgrph/crawl/{id}/pages}),
     * as {@code {crawl_id, nodes, next_cursor, total}}.
     *
     * @param cursor null for the first page, else the previous page's {@code next_cursor}
     *               (anything but a non-negative integer is answered with 422)
     * @param limit nodes per page, 1–{@value #MAX_PAGES_LIMIT}, or 0 for the API default (100)
     * @throws IllegalArgumentException {@code limit} is negative or above {@value #MAX_PAGES_LIMIT}
     */
    public Map<String, Object> getCrawlPages(String crawlId, String cursor, int limit) {
        return getCrawlPages(crawlId, cursor, limit, false);
    }

    /**
     * {@link #getCrawlPages(String, String, int)}, optionally with the
     * hierarchy's grouping folders. By default only fetched pages are
     * listed, each under the page the crawl found it on, and {@code total}
     * matches the crawl's {@code total_pages}. With {@code includeGrouping}
     * the displayed tree is returned as stored: grouping folders (never
     * fetched; {@code metadata.is_grouping} true, see {@link PageNode#isGrouping()})
     * with grouped pages under them.
     */
    public Map<String, Object> getCrawlPages(String crawlId, String cursor, int limit, boolean includeGrouping) {
        if (limit < 0 || limit > MAX_PAGES_LIMIT) {
            throw new IllegalArgumentException("limit must be 1-" + MAX_PAGES_LIMIT + " (or 0 for the default), was " + limit);
        }
        var params = new HashMap<String, String>();
        if (cursor != null) params.put("cursor", cursor);
        if (limit > 0) params.put("limit", String.valueOf(limit));
        if (includeGrouping) params.put("include_grouping", "true");
        return t.get("webgrph/crawl/" + seg(crawlId) + "/pages", params);
    }

    public Map<String, Object> cancelCrawl(String crawlId) { return t.post("webgrph/crawl/" + seg(crawlId) + "/cancel", null); }

    // ── Crawl, extract and download in one job ───────────────────────────────

    /** Most rows or pages one {@link #getCrawlExtractResults} or {@link #getCrawlExtractPages} call returns. */
    public static final int CRAWL_EXTRACT_MAX_LIMIT = 1000;

    /** {@link #startCrawlExtract(String, CrawlOptions, Map)} with the plan's limits; the API chooses what to extract. */
    public Map<String, Object> startCrawlExtract(String url) {
        return startCrawlExtract(url, null, null);
    }

    /**
     * Start a job that crawls a site, extracts every page and keeps the rows
     * for download ({@code POST webgrph/crawl-extract}; kobe-scraper
     * modules/webgrph/crawl_extract_router.py). It answers at once (HTTP 202)
     * with {@code {success, job_id, crawl_id, url, status, limits, links}}.
     * The plan must include Kolektr, and a test key is refused (403).
     *
     * @param options the crawl's limits, scope, budget, capture mode and session, as for
     *                {@link #startCrawl(String, CrawlOptions)} (limits of 0 are not sent;
     *                {@code extractSchema} is not used here), or null; the cost-control
     *                options ({@code includeResources}, {@code maxDataMb}, {@code estimateId},
     *                {@code costAcknowledged}, {@code urls}, {@code includePaths}) are sent when set
     * @param extract what to extract, in the API's own fields: {@code entity_type},
     *                {@code fields} (a list of names) or {@code schema}
     *                ({@code item_selector} and {@code fields} of
     *                {@code {name, selector, attribute, type}}); null lets the API choose
     * @throws dev.kloakd.sdk.errors.CostAcknowledgementRequiredException 409: a dashboard session
     *         started a job whose estimate requires consent without acknowledging it
     */
    public Map<String, Object> startCrawlExtract(String url, CrawlOptions options, Map<String, Object> extract) {
        var body = crawlBody(url, options != null ? options : CrawlOptions.builder().buildAsSet());
        if (extract != null) body.put("extract", extract);
        return t.post("webgrph/crawl-extract", body);
    }

    /** {@link #estimateCrawlExtract(String, CrawlOptions, Map)} with the plan's limits; the API chooses what to extract. */
    public CrawlEstimate estimateCrawlExtract(String url) {
        return estimateCrawlExtract(url, null, null);
    }

    /**
     * What a crawl-extract job with these options would do, before starting
     * it ({@code POST webgrph/crawl-extract/estimate}): as
     * {@link #estimateCrawl(String, CrawlOptions)}, with the extract time per
     * page in the duration. The body is the one
     * {@link #startCrawlExtract(String, CrawlOptions, Map)} sends. The plan
     * must include Kolektr. Not metered.
     */
    public CrawlEstimate estimateCrawlExtract(String url, CrawlOptions options, Map<String, Object> extract) {
        var body = estimateBody(url, options != null ? options : CrawlOptions.builder().buildAsSet());
        if (extract != null) body.put("extract", extract);
        return CrawlEstimate.from(t.post("webgrph/crawl-extract/estimate", body));
    }

    /** {@link #continueCrawlExtract(String, CrawlContinueOptions)} with no new limits (no body). */
    public Map<String, Object> continueCrawlExtract(String jobId) {
        return continueCrawlExtract(jobId, null);
    }

    /**
     * Go on with a crawl-extract job whose crawl stopped early
     * ({@code POST webgrph/crawl-extract/{job_id}/continue}): the crawl goes
     * on (asking again, as {@link #continueCrawl(String)} does, for the pages
     * an earlier part did not get; each attempt uses data), then the new
     * pages are extracted. With null or empty options no
     * body is sent; otherwise {@code {"max_pages"?, "max_depth"?, "max_data_mb"?}}, clamped
     * to the plan and only allowed to rise. Wait for the job again with
     * {@link #waitForCrawlExtract(String)}.
     *
     * <p>The API answers 202 with {@code {success, job_id, crawl_id, status,
     * limits: {max_pages, max_depth}, links}} and, when known, {@code time_budget_s},
     * {@code elapsed_s} and {@code max_data_mb}; {@link CrawlTiming#from(Map)} and
     * {@link CrawlDataUse#from(Map)} read the optional ones from the answer.
     *
     * @return the API's answer, every field as sent
     * @throws dev.kloakd.sdk.errors.ApiException 422 {@code continue_cannot_lower}: a limit is lower
     *         than the job's; 409 (the code in {@code getCode()}): {@code continue_needs_more_pages}
     *         (the crawl stopped at {@code max_pages}; give a larger {@code maxPages}),
     *         {@code continue_needs_more_data} (it stopped at its data limit; give a larger
     *         {@code maxDataMb}), {@code not_continuable} (the job cannot be continued), or
     *         {@code already_continuing}
     */
    public Map<String, Object> continueCrawlExtract(String jobId, CrawlContinueOptions options) {
        return t.post("webgrph/crawl-extract/" + seg(jobId) + "/continue", options == null ? null : options.toBody());
    }

    /**
     * A crawl-extract job's state ({@code GET webgrph/crawl-extract/{job_id}}):
     * {@code status} ({@code queued}, {@code crawling}, {@code extracting},
     * {@code completed}, {@code failed} or {@code cancelled}), {@code progress}
     * ({@code pages_crawled, pages_total, pages_extracted, pages_failed, items}),
     * {@code error}, {@code links}, {@code pages_by_method}, {@code shapes} and
     * {@code crawl}: the job's crawl ({@code status, is_partial, partial_reason,
     * pages_discovered, pages_fetched, pages_unfetched, cancelled, root_unfetched,
     * error, error_code}), or null before there is one. {@code time_budget_s},
     * {@code elapsed_s} and {@code est_remaining_s} are null until the crawl
     * reports them; {@link CrawlTiming#from(Map)} reads them. {@code data_used_mb},
     * {@code max_data_mb} and {@code include_resources} give the data used against the
     * job's limit; {@link CrawlDataUse#from(Map)} reads them. A job stopped at its
     * limit has {@code partial_reason} {@link #DATA_LIMIT}. The job itself is never
     * {@code held_quota}; its crawl can be ({@link #isCrawlExtractHeld}).
     */
    public Map<String, Object> getCrawlExtract(String jobId) {
        return t.get("webgrph/crawl-extract/" + seg(jobId), null);
    }

    /** {@link #waitForCrawlExtract(String, Duration, Duration)} with the default interval (3 s) and limit (60 min). */
    public Map<String, Object> waitForCrawlExtract(String jobId) {
        return waitForCrawlExtract(jobId, DEFAULT_POLL_INTERVAL, DEFAULT_POLL_TIMEOUT);
    }

    /**
     * Whether a crawl-extract status ({@link #getCrawlExtract}) says the
     * job's crawl is held for quota ({@code crawl.status} is {@code held_quota}).
     */
    public static boolean isCrawlExtractHeld(Map<String, Object> status) {
        return status != null && HELD_QUOTA.equals(str(mapField(status, "crawl"), "status"));
    }

    /**
     * Poll a crawl-extract job until it ends and return its last state,
     * whether {@code completed}, {@code failed} or {@code cancelled}. The
     * returned map is the API's status with one key added by the SDK,
     * {@code held} (a Boolean).
     *
     * <p>The wait also ends, with {@code held} true, when the job's crawl is
     * held ({@code crawl.status} is {@code held_quota}): the organisation's
     * quota ran out, and the job waits for its crawl. Nothing has failed.
     * The crawl resumes by itself when quota returns (an upgrade, a top-up
     * or a new billing period) and the job goes on under the same id, so
     * call this again later. A crawl held for 30 days ends failed
     * ({@code held_quota_expired}).
     *
     * @throws JobTimeoutException still running after {@code pollTimeout};
     *         {@link JobTimeoutException#getJobId()} is the job id
     */
    public Map<String, Object> waitForCrawlExtract(String jobId, Duration pollInterval, Duration pollTimeout) {
        long deadline = System.nanoTime() + pollTimeout.toNanos();
        while (true) {
            var status = getCrawlExtract(jobId);
            String state = str(status, "status");
            boolean ended = "completed".equals(state) || "failed".equals(state) || "cancelled".equals(state);
            boolean held = !ended && isCrawlExtractHeld(status);
            if (ended || held) {
                var result = new LinkedHashMap<String, Object>(status);
                result.put("held", held);
                return result;
            }
            if (System.nanoTime() > deadline) {
                throw new JobTimeoutException("crawl-extract job " + jobId + " still " + state
                        + " after " + pollTimeout, jobId);
            }
            try {
                Thread.sleep(pollInterval.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new KloakdException(0, "Interrupted while waiting for crawl-extract job " + jobId);
            }
        }
    }

    public Map<String, Object> crawlExtract(String url, CrawlOptions options, Map<String, Object> extract) {
        return crawlExtract(url, options, extract, DEFAULT_POLL_INTERVAL, DEFAULT_POLL_TIMEOUT);
    }

    /**
     * {@link #startCrawlExtract(String, CrawlOptions, Map)}, then
     * {@link #waitForCrawlExtract(String, Duration, Duration)}. A cancelled
     * job is returned, not thrown, and so is one whose crawl is held for
     * quota ({@code held} true; wait for its {@code job_id} again later).
     *
     * @throws JobFailedException  the job failed (its {@code error} is the message)
     * @throws JobTimeoutException still running after {@code pollTimeout}
     */
    public Map<String, Object> crawlExtract(String url, CrawlOptions options, Map<String, Object> extract,
            Duration pollInterval, Duration pollTimeout) {
        String jobId = str(startCrawlExtract(url, options, extract), "job_id");
        if (jobId == null) throw new KloakdException(0, "the API started a crawl-extract job without a job_id");
        var status = waitForCrawlExtract(jobId, pollInterval, pollTimeout);
        if ("failed".equals(str(status, "status"))) {
            String error = str(status, "error");
            throw new JobFailedException(error != null ? error : "Crawl-extract job " + jobId + " failed", jobId);
        }
        return status;
    }

    private static HashMap<String, String> rowFilters(String shape, String pageType, String kind) {
        var params = new HashMap<String, String>();
        if (shape != null) params.put("shape", shape);
        if (pageType != null) params.put("page_type", pageType);
        if (kind != null) params.put("kind", kind);
        return params;
    }

    private static void putLimit(Map<String, String> params, int limit) {
        if (limit < 0 || limit > CRAWL_EXTRACT_MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be 1-" + CRAWL_EXTRACT_MAX_LIMIT
                    + " (or 0 for the default), was " + limit);
        }
        if (limit > 0) params.put("limit", String.valueOf(limit));
    }

    public Map<String, Object> getCrawlExtractResults(String jobId, String cursor, int limit) {
        return getCrawlExtractResults(jobId, cursor, limit, null, null, null);
    }

    /**
     * One page of a job's extracted rows
     * ({@code GET webgrph/crawl-extract/{job_id}/results}), as
     * {@code {job_id, status, total, count, rows, next_cursor}}; a row is
     * {@code {page_url, page_type, row_kind, item_index, data, shape}}.
     * Rows can be read while the job runs.
     *
     * @param cursor   null for the first page, else the previous page's {@code next_cursor}
     *                 (null on the last page)
     * @param limit    rows per page, 1–{@value #CRAWL_EXTRACT_MAX_LIMIT}, or 0 for the API default (100)
     * @param shape    only rows of this shape (see the job's {@code shapes}), or null
     * @param pageType only rows from pages of this type, or null
     * @param kind     {@code item} or {@code page}, or null
     * @throws IllegalArgumentException {@code limit} is negative or above {@value #CRAWL_EXTRACT_MAX_LIMIT}
     */
    public Map<String, Object> getCrawlExtractResults(String jobId, String cursor, int limit,
            String shape, String pageType, String kind) {
        var params = rowFilters(shape, pageType, kind);
        putLimit(params, limit);
        if (cursor != null) params.put("cursor", cursor);
        return t.get("webgrph/crawl-extract/" + seg(jobId) + "/results", params);
    }

    public List<Map<String, Object>> crawlExtractAllResults(String jobId) {
        return crawlExtractAllResults(jobId, null, null, null);
    }

    /** Every row of a job, read by cursor {@value #CRAWL_EXTRACT_MAX_LIMIT} at a time (for a large job prefer {@link #downloadCrawlExtract}). */
    public List<Map<String, Object>> crawlExtractAllResults(String jobId, String shape, String pageType, String kind) {
        var rows = new ArrayList<Map<String, Object>>();
        String cursor = null;
        do {
            var page = getCrawlExtractResults(jobId, cursor, CRAWL_EXTRACT_MAX_LIMIT, shape, pageType, kind);
            rows.addAll(mapList(page, "rows"));
            cursor = str(page, "next_cursor");
        } while (cursor != null && !cursor.isEmpty());
        return Collections.unmodifiableList(rows);
    }

    /**
     * Some of a job's crawled pages and what each one's extraction came to
     * ({@code GET webgrph/crawl-extract/{job_id}/pages}), as
     * {@code {job_id, status, count, offset, pages}}; a page is
     * {@code {page_seq, page_url, page_type, title, status, method, item_count, detail, extracted_at}}.
     *
     * @param limit  pages returned, 1–{@value #CRAWL_EXTRACT_MAX_LIMIT}, or 0 for the API default
     * @param offset pages to skip (0 for the first)
     * @param status {@code extracted} or {@code failed}, or null for both
     * @throws IllegalArgumentException {@code limit} or {@code offset} is out of range
     */
    public Map<String, Object> getCrawlExtractPages(String jobId, int limit, int offset, String status) {
        if (offset < 0) throw new IllegalArgumentException("offset must not be negative, was " + offset);
        var params = new HashMap<String, String>();
        putLimit(params, limit);
        if (offset > 0) params.put("offset", String.valueOf(offset));
        if (status != null) params.put("status", status);
        return t.get("webgrph/crawl-extract/" + seg(jobId) + "/pages", params);
    }

    public ExportDownload exportCrawlExtract(String jobId, String format) {
        return exportCrawlExtract(jobId, format, null, null, null);
    }

    /**
     * A job's rows as a file, streamed
     * ({@code GET webgrph/crawl-extract/{job_id}/export}). Close the export
     * when done. For a job that has not completed the file holds the rows
     * stored so far ({@link ExportDownload#jobStatus()}), and
     * {@link ExportDownload#crawl()} says whether the crawl behind the rows
     * is partial, held or cancelled (the {@code X-Crawl-*} headers). The CSV
     * starts with a UTF-8 byte order mark.
     *
     * @param format {@code json}, {@code ndjson} or {@code csv}
     * @param shape    only rows of this shape, or null
     * @param pageType only rows from pages of this type, or null
     * @param kind     {@code item} or {@code page}, or null
     * @throws IllegalArgumentException {@code format} is none of the three
     */
    public ExportDownload exportCrawlExtract(String jobId, String format, String shape, String pageType, String kind) {
        var params = rowFilters(shape, pageType, kind);
        params.put("format", ExportDownload.checkFormat(format));
        return ExportDownload.of(t.download("webgrph/crawl-extract/" + seg(jobId) + "/export", params));
    }

    public SavedExport downloadCrawlExtract(String jobId, Path path, String format) {
        return downloadCrawlExtract(jobId, path, format, null, null, null);
    }

    /**
     * {@link #exportCrawlExtract(String, String, String, String, String)}
     * written to {@code path}. The file is created once the API has answered
     * 200, so a refused request leaves no file.
     */
    public SavedExport downloadCrawlExtract(String jobId, Path path, String format,
            String shape, String pageType, String kind) {
        return exportCrawlExtract(jobId, format, shape, pageType, kind).saveTo(path);
    }

    /**
     * Cancel a job ({@code POST webgrph/crawl-extract/{job_id}/cancel}):
     * {@code {success, job_id, crawl_id, status}}, with {@code status}
     * {@code cancelled} (it had not started) or {@code cancelling}. A job
     * that has ended is answered with 409 ({@link dev.kloakd.sdk.errors.ApiException}).
     */
    public Map<String, Object> cancelCrawlExtract(String jobId) {
        return t.post("webgrph/crawl-extract/" + seg(jobId) + "/cancel", null);
    }

    // ── Detected APIs, reader view, sessions (moved from Skanyr in 0.3.0) ─────

    public Map<String, Object> detectedApis(String pageUrl) {
        return t.get("webgrph/detected-apis", Map.of("page_url", pageUrl));
    }

    public Map<String, Object> readerView(String url, String crawlId) {
        return readerView(url, crawlId, null);
    }

    /** Reader view of a page ({@code crawlId}, {@code sessionArtifactId} may be null). */
    public Map<String, Object> readerView(String url, String crawlId, String sessionArtifactId) {
        return readerView(url, crawlId, sessionArtifactId, null);
    }

    /**
     * {@link #readerView(String, String, String)} with the hosts whose robots.txt stop you
     * acknowledge ({@code robots_acknowledged_hosts}; null or empty is not sent).
     *
     * @throws dev.kloakd.sdk.errors.RobotsDisallowedException 409: the site's robots.txt stops it
     */
    public Map<String, Object> readerView(String url, String crawlId, String sessionArtifactId,
                                          List<String> robotsAcknowledgedHosts) {
        var body = new HashMap<String, Object>();
        body.put("url", url);
        if (crawlId != null) body.put("crawl_id", crawlId);
        if (sessionArtifactId != null) body.put("session_artifact_id", sessionArtifactId);
        HttpTransport.putAcknowledgedHosts(body, robotsAcknowledgedHosts);
        return t.post("webgrph/reader-view", body);
    }

    /**
     * Discovery sessions, under {@code "items"}. {@code active_only} is always
     * sent: the API's default is true, so false must be explicit.
     */
    public Map<String, Object> listSessions(boolean activeOnly) {
        return t.get("webgrph/sessions", Map.of("active_only", String.valueOf(activeOnly)));
    }

    public Map<String, Object> saveSession(Map<String, Object> session) { return t.post("webgrph/sessions", session); }
    public Map<String, Object> getSession(String sessionId) { return t.get("webgrph/sessions/" + seg(sessionId), null); }
    public void deleteSession(String sessionId) { t.delete("webgrph/sessions/" + seg(sessionId)); }
    public Map<String, Object> endSession(String sessionId) { return t.post("webgrph/sessions/" + seg(sessionId) + "/end", null); }

    public Map<String, Object> updateSessionJob(String sessionId, String jobId) {
        return t.request("PATCH", "webgrph/sessions/" + seg(sessionId) + "/job", null, Map.of("job_id", jobId));
    }

    static PageNode parsePageNode(Map<String, Object> m) {
        var meta = mapField(m, "metadata");
        return new PageNode(str(m, "id"), str(m, "url"), str(m, "parent_url"), integer(m, "depth"),
                str(m, "category"), str(meta, "title"), strList(m, "children_urls"), meta);
    }
}
