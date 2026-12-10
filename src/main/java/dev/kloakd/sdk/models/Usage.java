package dev.kloakd.sdk.models;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The organisation's data use this billing period ({@code client.usage()};
 * {@code GET activity/usage}). {@code gbLimit} and {@code gbRemaining} are null
 * on an unlimited plan; {@code allowed} is false when new work would be refused
 * ({@code reason}, for example {@code gb_exhausted}).
 *
 * @param tier             the billing tier
 * @param allowed          whether new work is accepted
 * @param reason           why not, or null
 * @param periodStart      the period's start (ISO 8601), or null
 * @param periodEnd        the period's end (ISO 8601), or null
 * @param gbUsed           GB used this period
 * @param gbLimit          the plan's GB, or null when unlimited
 * @param gbRemaining      GB that remain, or null when unlimited
 * @param gbPct            the share used, or null
 * @param topupGbRemaining top-up GB that remain
 * @param byKindBytes      the period's bytes by kind of work (fetch, crawl, extract, ...)
 * @param periods          recent periods, newest first
 * @param raw              the whole response body
 */
public record Usage(String tier, boolean allowed, String reason, String periodStart, String periodEnd,
        double gbUsed, Double gbLimit, Double gbRemaining, Double gbPct, double topupGbRemaining,
        Map<String, Long> byKindBytes, List<Period> periods, Map<String, Object> raw) {

    /**
     * One billing period's data use.
     *
     * @param periodStart its start (ISO 8601), or null
     * @param periodEnd   its end (ISO 8601), or null
     * @param gbUsed      GB used in it
     */
    public record Period(String periodStart, String periodEnd, double gbUsed) {}

    /**
     * Read the answer.
     *
     * @param m the answer's body
     * @return the usage
     */
    public static Usage from(Map<String, Object> m) {
        Map<String, Long> kinds = new LinkedHashMap<>();
        if (m.get("by_kind_bytes") instanceof Map<?, ?> km) {
            km.forEach((k, v) -> {
                if (v instanceof Number n) kinds.put(String.valueOf(k), n.longValue());
            });
        }
        List<Period> periods = new ArrayList<>();
        if (m.get("periods") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> p) {
                    periods.add(new Period(str(p, "period_start"), str(p, "period_end"), num(p, "gb_used")));
                }
            }
        }
        return new Usage(str(m, "tier"), Boolean.TRUE.equals(m.get("allowed")), str(m, "reason"),
                str(m, "period_start"), str(m, "period_end"), num(m, "gb_used"), optNum(m, "gb_limit"),
                optNum(m, "gb_remaining"), optNum(m, "gb_pct"), num(m, "topup_gb_remaining"),
                Map.copyOf(kinds), List.copyOf(periods), m);
    }

    private static String str(Map<?, ?> m, String k) {
        return m.get(k) instanceof String s ? s : null;
    }

    private static double num(Map<?, ?> m, String k) {
        return m.get(k) instanceof Number n ? n.doubleValue() : 0.0;
    }

    private static Double optNum(Map<?, ?> m, String k) {
        return m.get(k) instanceof Number n ? n.doubleValue() : null;
    }
}
