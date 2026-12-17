package dev.kloakd.sdk.modules;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A Kloakd browser session with the common calls of a Playwright {@code Page}
 * (0.9.0). A selector is a Playwright selector (CSS, text=, xpath=, role=) or
 * {@link BrowserNamespace#ref(int)}, an element number from the last look.
 * Each call is one Kloakd step; a step that cannot be done throws
 * {@link dev.kloakd.sdk.errors.BrowserStepException}, and one that pays or
 * deletes throws {@link dev.kloakd.sdk.errors.ApprovalRequiredException}.
 * Close it (or use try-with-resources) to end the session.
 */
public final class KloakdPage implements AutoCloseable {

    private final BrowserNamespace browser;
    private final String sessionId;
    private final Map<String, Object> state;
    private Map<String, Object> look;
    private final Keyboard keyboard = new Keyboard();

    @SuppressWarnings("unchecked")
    KloakdPage(BrowserNamespace browser, Map<String, Object> state) {
        this.browser = browser;
        this.state = state;
        this.sessionId = String.valueOf(state.get("session_id"));
        this.look = state.get("page") instanceof Map<?, ?> p ? (Map<String, Object>) p : Map.of();
    }

    /** The session's id. */
    public String sessionId() { return sessionId; }

    /** The session as it was opened ({@code connect_url} for a CDP session). */
    public Map<String, Object> state() { return state; }

    /** The page as the last step saw it (url, title, elements, outline). */
    public Map<String, Object> look() { return look; }

    /** Playwright's {@code page.keyboard}. */
    public Keyboard keyboard() { return keyboard; }

    /** {@code page.keyboard()}: keys pressed on the focused element. */
    public final class Keyboard {
        public void press(String key) { step("press", null, Map.of("key", key)); }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> step(String action, String selector, Map<String, Object> args) {
        var all = new HashMap<String, Object>(args == null ? Map.of() : args);
        if (selector != null) all.put("selector", selector);
        var out = browser.step(sessionId, action, all);
        if (out.get("page") instanceof Map<?, ?> p) look = (Map<String, Object>) p;
        return out;
    }

    // navigation

    /** Go to {@code url}; returns the new look. */
    public Map<String, Object> navigate(String url) { step("goto", null, Map.of("url", url)); return look; }

    /** Playwright's {@code goto} ({@code goto} is a reserved word in Java). */
    public Map<String, Object> goTo(String url) { return navigate(url); }

    public Map<String, Object> goBack() { step("back", null, null); return look; }

    public Map<String, Object> reload() { return navigate(url()); }

    // acting

    public void click(String selector) { step("click", selector, null); }

    /** Clear the field, then type {@code value} into it. */
    public void fill(String selector, String value) {
        step("type", selector, Map.of("text", value, "clear", true));
    }

    /** Type {@code text} after what the field holds. */
    public void type(String selector, String text) {
        step("type", selector, Map.of("text", text, "clear", false));
    }

    /** Focus the element (a click into it), then press {@code key}. */
    public void press(String selector, String key) {
        step("type", selector, Map.of("text", "", "clear", false));
        keyboard.press(key);
    }

    /** Choose the option with this label (or value). */
    public List<String> selectOption(String selector, String value) {
        step("select", selector, Map.of("value", value));
        return List.of(value);
    }

    /** Scroll the page ("up" or "down"), or the element when {@code selector} is not null. */
    public void scroll(String direction, String selector) {
        step("scroll", selector, Map.of("direction", direction == null ? "down" : direction));
    }

    /** Wait in the browser (at least 0.1 s). */
    public void waitForTimeout(Duration d) {
        step("wait", null, Map.of("seconds", Math.max(0.1, d.toMillis() / 1000.0)));
    }

    /** Wait in the browser for {@code ms} milliseconds, as Playwright's {@code waitForTimeout(double)}. */
    public void waitForTimeout(double ms) { waitForTimeout(Duration.ofMillis((long) ms)); }

    // reading

    public String url() { return str(look.get("url")); }

    public String title() { return str(look.get("title")); }

    /** The page's visible text as Markdown. */
    public String text() {
        step("observe", null, Map.of("markdown", true));
        return str(look.get("markdown"));
    }

    /** The viewport as PNG bytes. */
    public byte[] screenshot() {
        step("observe", null, Map.of("screenshot", true));
        return Base64.getDecoder().decode(str(look.get("screenshot")));
    }

    /** The viewport as PNG bytes, also written to {@code path}. */
    public byte[] screenshot(Path path) {
        byte[] png = screenshot();
        try {
            Files.write(path, png);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return png;
    }

    /** Look again: the page's numbered elements and outline. */
    public Map<String, Object> observe() { step("observe", null, null); return look; }

    // ending

    /** End the session. */
    @Override
    public void close() { browser.close(sessionId); }

    private static String str(Object o) { return o == null ? "" : o.toString(); }
}
