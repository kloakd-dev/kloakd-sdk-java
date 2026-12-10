package dev.kloakd.sdk.models;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The organisation an API key acts for ({@code client.whoami()};
 * {@code GET /api/v1/auth/whoami}).
 *
 * @param organizationId   the organisation's id, which every route takes
 * @param organizationSlug its slug, as the app shows it, or null
 * @param organizationName its name, or null
 * @param planTier         the billing tier every route applies
 * @param entitledModules  the modules the plan includes
 * @param credential       {@code api_key}, {@code test_key} or {@code session}
 * @param raw              the whole response body
 */
public record WhoAmI(String organizationId, String organizationSlug, String organizationName, String planTier,
        List<String> entitledModules, String credential, Map<String, Object> raw) {

    /**
     * Read the answer.
     *
     * @param m the answer's body
     * @return the organisation
     */
    public static WhoAmI from(Map<String, Object> m) {
        List<String> modules = new ArrayList<>();
        if (m.get("entitled_modules") instanceof List<?> list) {
            for (Object o : list) modules.add(String.valueOf(o));
        }
        return new WhoAmI(str(m, "organization_id"), str(m, "organization_slug"), str(m, "organization_name"),
                str(m, "plan_tier"), List.copyOf(modules), str(m, "credential"), m);
    }

    private static String str(Map<String, Object> m, String k) {
        return m.get(k) instanceof String s ? s : null;
    }
}
