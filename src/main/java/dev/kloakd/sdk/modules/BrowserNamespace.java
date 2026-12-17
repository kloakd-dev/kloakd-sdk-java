package dev.kloakd.sdk.modules;

import dev.kloakd.sdk.errors.ApprovalRequiredException;
import dev.kloakd.sdk.errors.BrowserStepException;
import dev.kloakd.sdk.http.HttpTransport;

import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Browser sessions (0.9.0): a real browser on Kloakd's crawlers, through a
 * residential exit, that you drive one step at a time (kobe-scraper
 * {@code api/v1/browser_sessions.py},
 * {@code POST/GET/DELETE browser/sessions[/{id}][/actions]}). Access via
 * {@code client.browser()}.
 *
 * <p>{@link #page(String, OpenOptions)} opens one and returns a
 * {@link KloakdPage} with the common calls of a Playwright {@code Page}, so
 * moving a script off its own Playwright is mostly a change of calls. Each
 * call is one Kloakd step: Kloakd's own browser does the work and sends none
 * of the commands bot checks detect in a client's own CDP connection.
 *
 * <pre>{@code
 * try (var page = client.browser().page("https://example.com")) {
 *     page.fill("input[name=q]", "oolong");
 *     page.click("text=Search");
 *     System.out.println(page.title());
 * }
 * }</pre>
 */
public final class BrowserNamespace {

    static final String SESSIONS = "browser/sessions";
    /** How long {@link #open} waits for a browser still starting. */
    public static final Duration OPEN_WAIT = Duration.ofSeconds(120);
    static final String REF_PREFIX = "ref=";

    private final HttpTransport t;
    private Duration poll = Duration.ofSeconds(2);

    public BrowserNamespace(HttpTransport t) { this.t = t; }

    /** For tests: the wait between polls of a session still starting. */
    BrowserNamespace pollEvery(Duration d) { this.poll = d; return this; }

    /**
     * The selector for element {@code n} of the last look (the API's ref). Every
     * other selector is a Playwright selector (CSS, text=, xpath=, role=).
     */
    public static String ref(int n) { return REF_PREFIX + n; }

    /** Options for a new session; unset fields keep the API's defaults. */
    public static final class OpenOptions {
        String country;
        Integer idleS;
        Integer deadlineS;
        String sessionArtifactId;
        Boolean autoDismiss;
        boolean cdp;
        boolean cdpProtected;
        List<String> robotsAcknowledgedHosts;
        final Map<String, Object> extra = new LinkedHashMap<>();
        Duration wait = OPEN_WAIT;

        /** Exit country (ISO 3166 alpha-2). */
        public OpenOptions country(String v) { country = v; return this; }
        /** Close after this many seconds without a step (API default 120). */
        public OpenOptions idleS(int v) { idleS = v; return this; }
        /** Close after this many seconds in all (API default 600). */
        public OpenOptions deadlineS(int v) { deadlineS = v; return this; }
        /** A saved Fetchyr login: the session opens signed in. */
        public OpenOptions sessionArtifactId(String v) { sessionArtifactId = v; return this; }
        /** Close cookie banners and pop-ups (API default true). */
        public OpenOptions autoDismiss(boolean v) { autoDismiss = v; return this; }
        /** Also give a connect_url for your own Playwright, Puppeteer, Stagehand or Browser Use client. */
        public OpenOptions cdp(boolean v) { cdp = v; return this; }
        /** Hold back the commands bot checks look for on that CDP connection. */
        public OpenOptions cdpProtected(boolean v) { cdpProtected = v; return this; }
        /** Hosts whose robots.txt stop you acknowledge for this session. */
        public OpenOptions robotsAcknowledgedHosts(List<String> v) { robotsAcknowledgedHosts = v; return this; }
        /** Any other API field, sent as given. */
        public OpenOptions put(String field, Object value) { extra.put(field, value); return this; }
        /** How long {@link #open} waits for a browser still starting (default 120 s). */
        public OpenOptions waitFor(Duration v) { wait = v; return this; }

        Map<String, Object> body(String startUrl) {
            var body = new LinkedHashMap<String, Object>(extra);
            if (startUrl != null) body.put("start_url", startUrl);
            if (country != null) body.put("country", country);
            if (idleS != null) body.put("idle_s", idleS);
            if (deadlineS != null) body.put("deadline_s", deadlineS);
            if (sessionArtifactId != null) body.put("session_artifact_id", sessionArtifactId);
            if (autoDismiss != null) body.put("auto_dismiss", autoDismiss);
            if (cdp) body.put("cdp", true);
            if (cdpProtected) body.put("cdp_protected", true);
            HttpTransport.putAcknowledgedHosts(body, robotsAcknowledgedHosts);
            return body;
        }
    }

    /**
     * Open a session ({@code POST browser/sessions}) and wait until it is ready,
     * keeping the {@code connect_*} fields of a CDP session.
     */
    public Map<String, Object> open(String startUrl, OpenOptions options) {
        var opts = options == null ? new OpenOptions() : options;
        Map<String, Object> state = t.post(SESSIONS, opts.body(startUrl));
        long end = System.nanoTime() + opts.wait.toNanos();
        while ("starting".equals(state.get("status")) && System.nanoTime() < end) {
            try {
                Thread.sleep(poll.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return state;
            }
            var next = new HashMap<>(get(String.valueOf(state.get("session_id"))));
            for (var e : state.entrySet()) {
                if (e.getKey().startsWith("connect_")) next.putIfAbsent(e.getKey(), e.getValue());
            }
            state = next;
        }
        return state;
    }

    /** {@link #open(String, OpenOptions)} with the API's defaults. */
    public Map<String, Object> open(String startUrl) { return open(startUrl, null); }

    /** The session's state ({@code GET browser/sessions/{id}}). */
    public Map<String, Object> get(String sessionId) {
        return t.get("browser/sessions/" + HttpTransport.seg(sessionId), null);
    }

    /**
     * One step ({@code POST browser/sessions/{id}/actions}): observe, goto, click,
     * type, press, scroll, select, back, wait. {@code args} are the step's
     * fields; a {@code selector} made with {@link #ref(int)} is sent as ref.
     *
     * @return the answer, with the new look under {@code page}
     * @throws ApprovalRequiredException the step pays or deletes and waits for a person
     * @throws BrowserStepException the step could not be done
     */
    public Map<String, Object> step(String sessionId, String action, Map<String, Object> args) {
        var body = new LinkedHashMap<String, Object>();
        body.put("action", action);
        if (args != null) {
            for (var e : args.entrySet()) if (e.getValue() != null) body.put(e.getKey(), e.getValue());
        }
        if (body.get("selector") instanceof String sel) {
            if (sel.isEmpty()) {
                body.remove("selector");
            } else if (sel.startsWith(REF_PREFIX) && sel.substring(REF_PREFIX.length()).matches("\\d+")) {
                body.remove("selector");
                body.put("ref", Integer.parseInt(sel.substring(REF_PREFIX.length())));
            }
        }
        return checked(t.post("browser/sessions/" + HttpTransport.seg(sessionId) + "/actions", body));
    }

    /** End the session ({@code DELETE browser/sessions/{id}}). */
    public Map<String, Object> close(String sessionId) {
        return t.request("DELETE", "browser/sessions/" + HttpTransport.seg(sessionId), null, null);
    }

    /** Open a session and return it as a {@link KloakdPage}. */
    public KloakdPage page(String startUrl, OpenOptions options) {
        return new KloakdPage(this, open(startUrl, options));
    }

    /** {@link #page(String, OpenOptions)} with the API's defaults. */
    public KloakdPage page(String startUrl) { return page(startUrl, null); }

    @SuppressWarnings("unchecked")
    static Map<String, Object> checked(Map<String, Object> out) {
        if (!Boolean.FALSE.equals(out.get("ok"))) return out;
        var page = out.get("page") instanceof Map<?, ?> p ? (Map<String, Object>) p : null;
        if (out.get("needs_approval") instanceof Map<?, ?> a) {
            throw new ApprovalRequiredException((Map<String, Object>) a, page);
        }
        Object err = out.get("error");
        throw new BrowserStepException(err == null ? "the step failed" : err.toString(), "step_failed", page);
    }
}
