package dev.kloakd.sdk.modules;

import dev.kloakd.sdk.http.HttpTransport;
import dev.kloakd.sdk.models.ExtractOptions;
import dev.kloakd.sdk.models.ExtractSchema;
import dev.kloakd.sdk.models.ExtractionResult;

import java.util.*;

import static dev.kloakd.sdk.modules.EvadrNamespace.*;

/** Data Extraction module. Access via {@code client.kolektr()}. */
public final class KolektrNamespace {

    private final HttpTransport t;

    public KolektrNamespace(HttpTransport t) { this.t = t; }

    /** Extract structured data from a URL with the full Kolektr pipeline. */
    public ExtractionResult extract(String url) {
        return extract(url, ExtractOptions.builder().build());
    }

    /**
     * {@link #extract(String, ExtractOptions)} with these options.
     *
     * @param schemaSpec the fields to extract, or null: the shorthand
     *                   {@code {"title": "css:h1"}} (optionally with an
     *                   {@code "item_selector"} entry) or a full {@code {"fields": [...]}} spec
     */
    public ExtractionResult extract(String url, Map<String, ?> schemaSpec,
            String fetchArtifactId, String sessionArtifactId, String apiMapArtifactId) {
        return extract(url, ExtractOptions.builder().schema(schemaSpec).fetchArtifactId(fetchArtifactId)
                .sessionArtifactId(sessionArtifactId).apiMapArtifactId(apiMapArtifactId).build());
    }

    /**
     * Extract structured data from a URL ({@code POST kolektr/extract}). The
     * schema is sent as {@code schema_spec}: a shorthand {@code {field: "css:selector"}}
     * becomes {@code {"fields": [{"name", "selector"}]}} ({@link #schemaSpec}).
     * {@link ExtractOptions#itemSelector()} (or {@code item_selector} in the
     * schema) makes one record per element it matches, each field read inside
     * that element; a typed {@link ExtractSchema} is passed as
     * {@code schema(extractSchema.toMap())}. A blank or invalid CSS item
     * selector, or one with no fields, is answered with 422.
     * The API answers within about 85 s; a request still running then is
     * handed off as a job (HTTP 202), which this follows to its result with
     * the client's poll settings ({@link dev.kloakd.sdk.Kloakd.Builder#pollInterval});
     * a failed or expired job throws {@link dev.kloakd.sdk.errors.JobFailedException},
     * one still running at the poll timeout {@link dev.kloakd.sdk.errors.JobTimeoutException}.
     * Page extras (images, video and audio, fonts, stylesheets, tracking) are
     * off by default on every browser route: {@link ExtractOptions#includeResources()}
     * unset means none, and is then not sent.
     */
    public ExtractionResult extract(String url, ExtractOptions o) {
        var body = new HashMap<String, Object>();
        body.put("url", url);
        var spec = schemaSpec(o.schema(), o.itemSelector());
        if (spec != null) body.put("schema_spec", spec);
        if (o.level() != null) body.put("level", o.level());
        if (o.options() != null && !o.options().isEmpty()) body.put("options", o.options());
        if (o.fetchArtifactId() != null) body.put("fetch_artifact_id", o.fetchArtifactId());
        if (o.sessionArtifactId() != null) body.put("session_artifact_id", o.sessionArtifactId());
        if (o.apiMapArtifactId() != null) body.put("api_map_artifact_id", o.apiMapArtifactId());
        if (o.pipelineId() != null) body.put("pipeline_id", o.pipelineId());
        if (o.includeResources() != null) body.put("include_resources", o.includeResources());
        HttpTransport.putAcknowledgedHosts(body, o.robotsAcknowledgedHosts());
        return parseExtractionResult(t.postFollowing("kolektr/extract", body));
    }

    /** @deprecated use {@link #extract(String)}. */
    @Deprecated
    public ExtractionResult page(String url) {
        return extract(url);
    }

    public ExtractionResult extractHtml(String html, String url) {
        return extractHtml(html, url, null);
    }

    /** Extract from HTML you already have ({@code POST kolektr/extract/html}); the schema as for {@link #extract}. */
    public ExtractionResult extractHtml(String html, String url, Map<String, ?> schemaSpec) {
        return extractHtml(html, url, schemaSpec, null);
    }

    /**
     * {@link #extractHtml(String, String, Map)} with an item selector: one
     * record per element {@code itemSelector} matches, each field read inside it.
     *
     * @param itemSelector CSS selector of the repeated item, or null
     */
    public ExtractionResult extractHtml(String html, String url, Map<String, ?> schemaSpec, String itemSelector) {
        return extractHtml(html, url, schemaSpec, itemSelector, null);
    }

    /**
     * {@link #extractHtml(String, String, Map, String)} with the page extras the
     * extraction may load ({@code include_resources}; {@link dev.kloakd.sdk.models.ResourceTypes}). Page
     * extras are off by default on every browser route: null (unset) means none,
     * and is then not sent.
     *
     * @param itemSelector     CSS selector of the repeated item, or null
     * @param includeResources the page extras to load, or null
     */
    public ExtractionResult extractHtml(String html, String url, Map<String, ?> schemaSpec, String itemSelector,
            List<String> includeResources) {
        var body = new HashMap<String, Object>();
        body.put("html", html);
        body.put("url", url);
        var spec = schemaSpec(schemaSpec, itemSelector);
        if (spec != null) body.put("schema_spec", spec);
        if (includeResources != null) body.put("include_resources", includeResources);
        return parseExtractionResult(t.post("kolektr/extract/html", body));
    }

    /**
     * The API's {@code schema_spec} (modules/kolektr/router.py SchemaSpec):
     * a map with a {@code fields} list is sent as given; a shorthand
     * {@code {name: "css:selector"}} (the {@code css:} prefix optional)
     * becomes {@code {"fields": [{"name": name, "selector": selector}]}}; a
     * shorthand value that is itself a map ({@code {"selector", "attribute", "type"}})
     * becomes that field with its name. In the shorthand an {@code "item_selector"}
     * entry with a string value is the spec's {@code item_selector} (since
     * 0.6.0), not a field. Null or empty gives null.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> schemaSpec(Map<String, ?> schema) {
        if (schema == null || schema.isEmpty()) return null;
        if (schema.get("fields") instanceof List<?>) return (Map<String, Object>) schema;
        var fields = new ArrayList<Map<String, Object>>();
        String itemSelector = null;
        for (var e : schema.entrySet()) {
            if (ITEM_SELECTOR.equals(e.getKey()) && e.getValue() instanceof String sel) {
                itemSelector = sel;
                continue;
            }
            var field = new LinkedHashMap<String, Object>();
            field.put("name", e.getKey());
            if (e.getValue() instanceof Map<?, ?> m) {
                for (var f : m.entrySet()) field.put(String.valueOf(f.getKey()), f.getValue());
                field.put("name", e.getKey());
            } else if (e.getValue() != null) {
                String sel = String.valueOf(e.getValue());
                field.put("selector", sel.startsWith("css:") ? sel.substring(4) : sel);
            }
            fields.add(field);
        }
        if (itemSelector == null) return Map.of("fields", fields);
        var spec = new LinkedHashMap<String, Object>();
        spec.put("fields", fields);
        spec.put(ITEM_SELECTOR, itemSelector);
        return spec;
    }

    private static final String ITEM_SELECTOR = "item_selector";

    /**
     * {@link #schemaSpec(Map)} with {@code itemSelector} set as the spec's
     * {@code item_selector} (replacing one in {@code schema}); null leaves the
     * spec as {@link #schemaSpec(Map)} gives it.
     *
     * @throws IllegalArgumentException {@code itemSelector} is blank, or given
     *         without any field (the API answers both with 422)
     */
    public static Map<String, Object> schemaSpec(Map<String, ?> schema, String itemSelector) {
        var spec = schemaSpec(schema);
        if (itemSelector == null) return spec;
        if (itemSelector.isBlank()) throw new IllegalArgumentException("itemSelector must not be blank");
        if (spec == null || !(spec.get("fields") instanceof List<?> fs) || fs.isEmpty()) {
            throw new IllegalArgumentException("itemSelector needs at least one field");
        }
        var out = new LinkedHashMap<String, Object>(spec);
        out.put(ITEM_SELECTOR, itemSelector.strip());
        return out;
    }

    // ── API data ──────────────────────────────────────────────────────────────
    // {api_endpoint:path} is the API endpoint's URL; it is sent percent-encoded
    // as one segment, so its own '/', '?' and '#' survive.

    public Map<String, Object> getApiData(String apiEndpoint) { return getApiData(apiEndpoint, null); }

    /** Cached records of a detected API endpoint ({@code endpointHash} may be null). */
    public Map<String, Object> getApiData(String apiEndpoint, String endpointHash) {
        return t.get("kolektr/api-data/" + seg(apiEndpoint), params("endpoint_hash", endpointHash));
    }

    public Map<String, Object> getApiDataPaginated(String apiEndpoint, int offset, int limit) {
        return getApiDataPaginated(apiEndpoint, offset, limit, null);
    }

    public Map<String, Object> getApiDataPaginated(String apiEndpoint, int offset, int limit, String endpointHash) {
        var p = params("endpoint_hash", endpointHash);
        p.put("offset", String.valueOf(offset));
        p.put("limit", String.valueOf(limit));
        return t.get("kolektr/api-data/" + seg(apiEndpoint) + "/paginated", p);
    }

    public Map<String, Object> extractAllApiData(String apiEndpoint) { return extractAllApiData(apiEndpoint, null, null); }

    /** Start a job extracting every record of an API ({@code endpointHash}, {@code maxRecords} may be null). */
    public Map<String, Object> extractAllApiData(String apiEndpoint, String endpointHash, Integer maxRecords) {
        return extractAllApiData(apiEndpoint, endpointHash, maxRecords, null);
    }

    /**
     * {@link #extractAllApiData(String, String, Integer)} with the hosts whose robots.txt
     * stop you acknowledge: sent as the query parameter {@code robots_acknowledged_hosts},
     * once per host (null or empty is not sent).
     *
     * @throws dev.kloakd.sdk.errors.RobotsDisallowedException 409: the API's robots.txt stops it
     */
    public Map<String, Object> extractAllApiData(String apiEndpoint, String endpointHash, Integer maxRecords,
                                                 List<String> robotsAcknowledgedHosts) {
        var p = params("endpoint_hash", endpointHash);
        if (maxRecords != null) p.put("max_records", String.valueOf(maxRecords));
        String path = "kolektr/api-data/" + seg(apiEndpoint) + "/extract-all";
        if (robotsAcknowledgedHosts == null || robotsAcknowledgedHosts.isEmpty()) {
            return t.request("POST", path, Map.of(), p);
        }
        // A repeated query parameter: written into the path, with the others.
        var q = new StringJoiner("&");
        p.forEach((k, v) -> q.add(enc(k) + "=" + enc(v)));
        for (String host : robotsAcknowledgedHosts) q.add(enc(HttpTransport.ROBOTS_ACKNOWLEDGED_HOSTS) + "=" + enc(host));
        return t.request("POST", path + "?" + q, Map.of(), null);
    }

    private static String enc(String value) {
        return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
    }

    // ── Content ──────────────────────────────────────────────────────────────

    public Map<String, Object> listContent() { return listContent(0, 0, null); }

    /** Stored content items (page/pageSize 0 for the defaults, 1 and 20; {@code search} matches URL or title).
     *  {@code page} is from 1 and {@code pageSize} 1 to 100; the API answers 422 outside them. */
    public Map<String, Object> listContent(int page, int pageSize, String search) {
        var p = paging("page", page, "page_size", pageSize);
        if (search != null) p.put("search", search);
        return t.get("kolektr/content", p);
    }

    public Map<String, Object> getContent(String itemId) { return t.get("kolektr/content/" + seg(itemId), null); }
    public void deleteContent(String itemId) { t.delete("kolektr/content/" + seg(itemId)); }

    // ── Jobs ─────────────────────────────────────────────────────────────────

    public Map<String, Object> listJobs() { return listJobs(0, 0, null); }

    /** Extraction jobs (page/limit 0 for the defaults, 1 and 20; {@code statusFilter} may be null).
     *  {@code page} is from 1 and {@code limit} 1 to 100; the API answers 422 outside them. */
    public Map<String, Object> listJobs(int page, int limit, String statusFilter) {
        var p = paging("page", page, "limit", limit);
        if (statusFilter != null) p.put("status_filter", statusFilter);
        return t.get("kolektr/jobs", p);
    }

    public Map<String, Object> getJob(String jobId) { return t.get("kolektr/jobs/" + seg(jobId), null); }
    public Map<String, Object> getJobStatus(String jobId) { return t.get("kolektr/extraction-jobs/" + seg(jobId) + "/status", null); }

    // ── Scraper config ───────────────────────────────────────────────────────

    public Map<String, Object> listScrapers() { return listScrapers(0, 0, null); }

    /** Scraper configs (page/pageSize 0 for the defaults, 1 and 20; {@code isTemplate} null for all).
     *  {@code page} is from 1 and {@code pageSize} 1 to 100; the API answers 422 outside them. */
    public Map<String, Object> listScrapers(int page, int pageSize, Boolean isTemplate) {
        var p = paging("page", page, "page_size", pageSize);
        if (isTemplate != null) p.put("is_template", String.valueOf(isTemplate));
        return t.get("kolektr/scrapers", p);
    }

    public Map<String, Object> createScraper(Map<String, Object> config) { return t.post("kolektr/scrapers", config); }
    public Map<String, Object> getScraper(String scraperId) { return t.get("kolektr/scrapers/" + seg(scraperId), null); }
    public Map<String, Object> updateScraper(String scraperId, Map<String, Object> updates) { return t.patch("kolektr/scrapers/" + seg(scraperId), updates); }
    public void deleteScraper(String scraperId) { t.delete("kolektr/scrapers/" + seg(scraperId)); }

    // ── helpers ──────────────────────────────────────────────────────────────

    static Map<String, String> params(String key, String value) {
        var p = new LinkedHashMap<String, String>();
        if (value != null) p.put(key, value);
        return p;
    }

    static Map<String, String> paging(String pageKey, int page, String sizeKey, int size) {
        var p = new LinkedHashMap<String, String>();
        if (page > 0) p.put(pageKey, String.valueOf(page));
        if (size > 0) p.put(sizeKey, String.valueOf(size));
        return p;
    }

    // ── parsers ──────────────────────────────────────────────────────────────

    static ExtractionResult parseExtractionResult(Map<String, Object> m) {
        return new ExtractionResult(
                bool(m, "success"), str(m, "url"), str(m, "method"),
                mapList(m, "records"), integer(m, "total_records"),
                integer(m, "pages_scraped"),
                nestedArtifactId(m), str(m, "job_id"), str(m, "error"),
                bool(m, "auth_required"), str(m, "discovery_id"),
                str(m, "level"), str(m, "level_reason"),
                m.get("login_options") instanceof Map<?, ?> ? mapField(m, "login_options") : null);
    }
}
