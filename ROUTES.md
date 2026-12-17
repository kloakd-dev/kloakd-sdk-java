# Routes called by the Java SDK

## 0.9.0: browser sessions

From kobe-scraper `api/v1/browser_sessions.py` (main eec50a9; `selector` on
steps from kobe-scraper PR 36). The four routes are listed in
`src/test/resources/routes-browser-2026-12-17.tsv`.

| Method | Path | 0.9.0 |
|---|---|---|
| POST | browser/sessions | `browser().open`, `browser().page` |
| GET | browser/sessions/{session_id} | `browser().get`; `open` polls it while the session is `starting` |
| POST | browser/sessions/{session_id}/actions | `browser().step` and every `KloakdPage` call |
| DELETE | browser/sessions/{session_id} | `browser().close`, `KloakdPage.close` |

## 0.8.1: whoami and usage

From kobe-scraper `kernel/whoami_router.py` and
`api/v1/kernel/activity_router.py` (`activity_usage`); both routes were in
the backend's list.

| Method | Path | 0.8.1 |
|---|---|---|
| GET | /api/v1/auth/whoami | `whoami()` and `Builder#buildFromApiKey()`; the path is from the API root, not under the organisation |
| GET | activity/usage | `usage()` |

## 0.8.0: crawl resource counts and Kolektr list bounds

From kobe-scraper main 3ea9db55. No route is added or removed.

| Call | Java method | Notes |
|---|---|---|
| `GET webgrph/crawl/{crawl_id}` | `waitForCrawl`, `crawl` | `resource_bytes`, `blocked_requests` (`CrawlStatusResponse`, `modules/webgrph/router.py:197-198`) into `CrawlResult.resourceBytes()`, `blockedRequests()`; `ResourceCounts.from(map)` reads them from any status map |
| `GET webgrph/crawl/{crawl_id}/pages` | `getCrawlPages`, `waitForCrawl` | `metadata.resource_bytes`, `metadata.blocked_requests` (`NodeMetadata`, `router.py:112-113`): `PageNode.resourceBytes()`, `blockedRequests()` |
| `GET kolektr/jobs` | `listJobs(page, limit, statusFilter)` | `page` from 1, `limit` 1 to 100; 422 outside them (`modules/kolektr/router.py:947`, `:953-954`) |
| `GET kolektr/scrapers` | `listScrapers(page, pageSize, isTemplate)` | `page` from 1, `page_size` 1 to 100; 422 outside them (`router.py:1045-1046`) |
| `GET kolektr/content` | `listContent(page, pageSize, search)` | `page` from 1, `page_size` 1 to 100; 422 outside them (`router.py:1189-1190`) |

## 0.8.0: robots.txt acknowledgement

Against kobe-scraper `core/compliance/robots.py` (`ACK_FIELD =
"robots_acknowledged_hosts"`, `RobotsAcknowledgementField`, at most 50 hosts)
and the routes whose request models take it. No route is added; these calls
also send `robots_acknowledged_hosts` (a list of bare hosts) when it is set,
and read 409 `ROBOTS_DISALLOWED` (`RobotsDisallowedException`) and 503
`ROBOTS_CHECK_UNAVAILABLE` (`RobotsCheckUnavailableException`; reason
`exits_refused`: `RobotsExitsRefusedException`).

| Call | Java method | Notes |
|---|---|---|
| `POST evadr/fetch` | `evadr().fetch` | `FetchOptions.robotsAcknowledgedHosts` |
| `POST evadr/fetch/async` | `startFetchJob`, `fetchAsync`, `fetchStream` | same |
| `POST evadr/scan`, `POST evadr/profile` | `scan(url, hosts)`, `profile(url, hosts)` | |
| `POST kolektr/extract` | `kolektr().extract` | `ExtractOptions.robotsAcknowledgedHosts`; not `extract/html` (it fetches nothing) |
| `POST kolektr/api-data/{api_endpoint}/extract-all` | `extractAllApiData(endpoint, hash, maxRecords, hosts)` | a query parameter, repeated once per host |
| `POST webgrph/crawl`, `webgrph/crawl/estimate`, `webgrph/crawl-extract`, `webgrph/crawl-extract/estimate` | `startCrawl`, `crawl`, `crawlStream`, `estimateCrawl`, `startCrawlExtract`, `crawlExtract`, `estimateCrawlExtract`; `client.crawl`, `client.crawlStream` | `CrawlOptions.robotsAcknowledgedHosts` |
| `POST webgrph/crawl/{id}/continue`, `webgrph/crawl-extract/{job_id}/continue` | `continueCrawl`, `continueCrawlExtract` | `CrawlContinueOptions.robotsAcknowledgedHosts`; hosts alone make a body |
| `POST webgrph/map`, `POST webgrph/reader-view` | `mapSite(url, maxUrls, hosts)`, `readerView(url, crawlId, sessionArtifactId, hosts)` | |
| `POST skanyr/sync` | `sync(siteId, urls, policy, hosts)` | |
| `POST parlyr/chat` | `chat(sessionId, message, hosts)`, `chatStream(...)` | a stop is an `error` event in the stream, not a 409 |
| `POST scraping/unified` | `client.unifiedScrape` | `UnifiedScrapeOptions.robotsAcknowledgedHosts` |
| `POST batch-jobs` | `client.createBatchJob` | `BatchJobOptions.robotsAcknowledgedHosts` |

Not called by this SDK, though they take the field: `analysis/complexity`,
`analysis/site-profile`, `analysis/page-structure`, `analysis/element-preview`,
`analysis/validate-selectors` and `batch/url-import`.

## 0.8.0: cost control

Against the cost-control contract of 15 November 2026
(`COST-CONTROL-CONTRACT.md`, sections 1–5 and 8; the backend is built to it
in parallel). The three new routes are listed in
`src/test/resources/routes-contract-2026-11-15.tsv`, not in the generated
`routes.tsv`. Checked on 15 Nov against the route table of kobe-scraper feature/2026-11-15-cost-control at f6403fc5, generated with the module routers mounted as `kernel/bootstrap.py` does: it matches the Python SDK's 286-row list (this SDK's `routes.tsv` plus the two contract files) except routes these lists have never carried (FastAPI's `/docs`, `/redoc`, `/openapi.json`, and the watcher and crawler health routes under `/api/v1/health/`, which take the watch token), so the list stands as the generated one.

| Call | Java method | Notes |
|---|---|---|
| `POST webgrph/map` | `webgrph().mapSite` | body `{url, max_urls?}`; returns `SiteMap`; metered like a crawl |
| `GET artifacts/{artifact_id}` | `getArtifact` | returns `Artifact` (`final_url`, `status_code`, `verified`, `content_url` too); 404 `Artifact not found` for anything but your fetched pages; 403 wrong organisation; 422 id not a UUID |
| `GET artifacts/{artifact_id}/content` | `downloadArtifact` | the page's HTML bytes (`text/html; charset=utf-8`, attachment `<host>-<id8>.html`); same errors |
| `POST webgrph/crawl`, `POST webgrph/crawl-extract` | `startCrawl`, `crawl`, `startCrawlExtract`, `crawlExtract` | also `include_resources?`, `max_data_mb?`, `estimate_id?`, `cost_acknowledged?` (only when true), `urls?`, `include_paths?`; 409 `cost_acknowledgement_required` |
| `POST evadr/fetch`, `POST evadr/fetch/async` | `evadr().fetch`, `startFetchJob`, `fetchAsync`, `fetchStream` | also `include_resources?` (`FetchOptions`) |
| `POST kolektr/extract`, `POST kolektr/extract/html` | `kolektr().extract` (`ExtractOptions`), `extractHtml(..., includeResources)` | also `include_resources?` |
| `POST webgrph/crawl/estimate`, `POST webgrph/crawl-extract/estimate` | `estimateCrawl`, `estimateCrawlExtract` | also `include_resources?` (and `capture_mode?` as before); answer adds `include_resources` (the effective set), `include_resources_locked`, `data`, `share_of_remaining`, `consent_required`, `risks`, `suggested_max_data_mb`, `estimate_id` |
| `POST webgrph/crawl/{crawl_id}/continue`, `POST webgrph/crawl-extract/{job_id}/continue` | `continueCrawl`, `continueCrawlExtract` | body also `max_data_mb?` |
| `GET webgrph/crawl/{crawl_id}`, `GET webgrph/crawl-extract/{job_id}` | `waitForCrawl`, `crawl`; `CrawlDataUse.from` | `data_used_mb`, `max_data_mb`, `include_resources`; `partial_reason` `data_limit` |

## 0.8.0: crawl estimate and continue with options

Against the crawl-estimate contract of 14 November 2026 (the backend is
built to it in parallel). The three new routes are listed in
`src/test/resources/routes-contract-2026-11-14.tsv`, not in the generated
`routes.tsv`.

| Call | Java method | Notes |
|---|---|---|
| `POST webgrph/crawl/estimate` | `webgrph().estimateCrawl` | body as `POST webgrph/crawl`; returns `CrawlEstimate`; not metered |
| `POST webgrph/crawl-extract/estimate` | `webgrph().estimateCrawlExtract` | body as `POST webgrph/crawl-extract`; needs Kolektr |
| `POST webgrph/crawl/{crawl_id}/continue` | `webgrph().continueCrawl(crawlId, CrawlContinueOptions)` | optional body `{max_pages?, max_depth?}`; none when no options; 422 `continue_cannot_lower`; 409 |
| `POST webgrph/crawl-extract/{job_id}/continue` | `webgrph().continueCrawlExtract` | same body; 202 `{success, job_id, crawl_id, status, limits, links, time_budget_s?, elapsed_s?, max_data_mb?}`; 409 `continue_needs_more_pages`, `continue_needs_more_data`, `not_continuable`, `already_continuing`; 422 `continue_cannot_lower` |
| `GET webgrph/crawl/{crawl_id}` | `waitForCrawl`, `crawl` | `time_budget_s`, `elapsed_s`, `est_remaining_s` read into `CrawlResult` |
| `GET webgrph/crawl-extract/{job_id}` | `getCrawlExtract` + `CrawlTiming.from` | the same three fields |

## 0.7.0: batch jobs and the unified scrape

Checked against kobe-scraper integration/2026-11-12b (228857dc):
`kernel/jobs_runs_router.py`, `application/jobs/batch_control.py` and
`api/v1/endpoints/unified_scraping.py`. `src/test/resources/routes.tsv` is
generated from that checkout: 280 rows. The 12 `performance/...` routes are
gone from the API; the SDK called none of them.
`BatchUnifiedTest.theNewMethodsCallLiveRoutes` checks the new calls (they
are made on the client's transport, outside the namespace scan of
`LiveRoutesTest`).

| Call | Java method | Notes |
|---|---|---|
| `POST batch-jobs` | `client.createBatchJob` | body `{urls, extraction_config?, crawl_id?, entity_type?, fields?}`; 201; 403 `test_key_not_allowed`, 409 `concurrent_limit`, 413 `batch_too_large`, 422 for no URLs, 503 `dispatch_failed`; a body that is not an object, or `urls` that is not a list, is 422 with FastAPI's validation list in `detail` (kobe-scraper fdc554a4, `BatchJobCreate`, GAP-BATCH-12) |
| `GET batch-jobs` | `client.listBatchJobs` | `page`, `page_size` (1–100); `status`, repeated for several states (`pending`, `running`, `paused`, `completed`, `failed`, `cancelled`, `held_quota`; any other value 422), and `total` then counts the matching batches (kobe-scraper fdc554a4, GAP-BATCH-10); the SDK sends it from `listBatchJobs(page, pageSize, statuses)` (GAP-SDK-32) |
| `GET batch-jobs/{batch_job_id}` | `client.getBatchJob` | |
| `GET batch-jobs/{batch_job_id}/results` | `client.getBatchJobResults` | `limit` (1–1000), `offset`; each item is `{job_id, url, status, extracted_data, api_data}` |
| `POST batch-jobs/{batch_job_id}/pause` | `client.pauseBatchJob` | only a running batch; a paused one answers 200 unchanged; otherwise 409 `invalid_batch_transition` |
| `POST batch-jobs/{batch_job_id}/resume` | `client.resumeBatchJob` | only a paused batch; a running one answers 200 unchanged; otherwise 409 `invalid_batch_transition`; 409 `concurrent_limit`; 503 `dispatch_failed` (paused again) |
| `POST batch-jobs/{batch_job_id}/cancel` | `client.cancelBatchJob` | a cancelled one answers 200 unchanged; 409 `invalid_batch_transition` once completed or failed |
| `POST scraping/unified` | `client.unifiedScrape` | body `{url, prompt?, mode?, schema?, options?, context?, constraints?, session_artifact_id?}`; a 202 hand-off is followed through `GET handoff/{job_id}`; 403 `test_key_not_allowed`, `module_not_entitled` |
| `GET scraping/unified/{job_id}` | `client.getUnifiedScrape` | |

Not covered, by choice: `DELETE batch/{batch_job_id}`, `POST batch/url-import`
and the event stream `GET batch-jobs/{batch_job_id}/stream`. There is no
batch waiter.

## 0.7.0: checked against kobe-scraper 6bd19e9b

`src/test/resources/routes.tsv` was then the route list of kobe-scraper main
6bd19e9b (292 rows), replaced whole. `LiveRoutesTest` finds 118 calls in the
SDK's namespaces and each is in the list.

New calls:

| Call | Java method | Notes |
|---|---|---|
| `POST webgrph/crawl/{crawl_id}/continue` | `webgrph().continueCrawl` | no body; 202 `{success, crawl_id, status: "queued"}`; 409 when the crawl cannot be continued, an unknown ID included (`modules/webgrph/router.py` `continue_crawl`) |
| `POST fetchyr/login-sessions` | `fetchyr().startLoginSession` | body `target_url` and, when set, `method`, `cookies`, `user_agent`, `country`; 202 (interactive) or 201 (cookies), read as `LoginSession` (`modules/fetchyr/router.py` `LoginSessionRequest`, `LoginSessionResponse`) |
| `GET fetchyr/sessions/{artifact_id}` | `fetchyr().getSession` | read as `SessionStatus` |
| `POST fetchyr/sessions/{artifact_id}/resume` | `fetchyr().resumeSession` | no body; `SessionStatus`; 409 when not paused or signed out |

Changed reads of calls the SDK already made:

| Call | Java method | Change |
|---|---|---|
| `POST webgrph/crawl` | `webgrph().startCrawl` | `status` is no longer read: `CrawlResponse` has none. `CrawlResult.status()` is null |
| `GET webgrph/crawl/{crawl_id}` | `webgrph().crawl`, `waitForCrawl`, `crawlAll`, `client.crawl` | `url` is no longer read (`CrawlStatusResponse` has none); `message`, `is_partial`, `partial_reason`, `resumable`, `pages_discovered`, `pages_fetched`, `pages_unfetched`, `error_code` are read; the wait stops on `held_quota`. `waitForCrawl(crawlId)` is public with the default interval and timeout |
| `GET webgrph/crawl/{crawl_id}/pages` | `getCrawlPages` | `PageNode.fetchStatus()`, `fetchError()` read `metadata.fetch_status`, `metadata.fetch_error` |
| `GET webgrph/crawl-extract/{job_id}` | `waitForCrawlExtract`, `crawlExtract` | the wait stops when `crawl.status` is `held_quota`; the returned map has an SDK-added `held` key |
| `GET webgrph/crawl-extract/{job_id}/export` | `exportCrawlExtract`, `downloadCrawlExtract` | `X-Crawl-Status`, `-Partial`, `-Partial-Reason`, `-Pages-Discovered`, `-Pages-Fetched`, `-Pages-Unfetched`, `-Cancelled`, `-Root-Unfetched` read as `ExportCrawl` (`modules/webgrph/crawl_extract_router.py`) |
| `GET batch-jobs/{batch_job_id}/export` | `client.exportBatchJob`, `downloadBatchJob` | no change in the call; it sends no `X-Job-Status` or `X-Crawl-*` header, so `jobStatus()` and `crawl()` are null (`kernel/batch_export_router.py`) |
| `POST kolektr/extract`, `extract/html` | `kolektr().extract`, `extractHtml` | `level`, `level_reason`, `login_options` read (`modules/kolektr/router.py` `ExtractResponse`) |
| `POST nexus/reason` | `nexus().reason(queryType, parameters, perceptionId, timeoutSecs)` | `timeout_secs` sent when set (`modules/nexus/router.py` `ReasonRequest`) |

Routes gone from the list since the last check, none of them called by the
SDK: the five `webgrph/analytics/*` dashboard routes
(`modules/webgrph/analytics_router.py` no longer exists), `jobs/{job_id}/progress*`,
`progress/phases*` and `progress/summary`, `scraping/clarify`,
`users/authenticate`, and the `workspaces/{workspace_id}` content routes.

Still not covered by the SDK:

- The batch event stream, `DELETE batch/{batch_job_id}` and `POST
  batch/url-import`; there is no batch waiter. (The other batch routes and
  the unified scrape are covered: see the section above.)
- Extract-all jobs (`kolektr().getJobStatus` and the other job reads) have no
  waiter: a `held_quota` status is returned as the API sends it, with no
  `held` flag.
- `webgrph().crawlStream` and `crawlEvents` pass the API's events on as they
  come; the SDK adds nothing for a held crawl there.
- The interactive login's steps after `startLoginSession` are the existing
  auth-chain calls; there is no one-call wait for the login to finish.
- `CrawlOptions.builder().build()` still fills depth 3 and 100 pages and
  `client.crawl` sends them. `buildAsSet()` and the `webgrph()` calls send
  `max_depth` and `max_pages` only when set.
- Activity, webhooks, billing, invitations, the playground and the ops
  routes in the list are not called.

## 0.6.0 → 0.7.0

Checked at the time against kobe-scraper e5e358aa; that code is now on main.
The route list was then edited by hand (one row removed, seven added); it
has since been replaced (see above). `LiveRoutesTest` now also scans
`download(...)` calls.

| Call | Java method | 0.7.0 |
|---|---|---|
| `POST nexus/execute` | — | removed from the API (`modules/nexus/router.py`) and the SDK (`nexus().execute`) |
| `POST nexus/knowledge` | — | no longer called (`nexus().knowledge` removed): the body is now `{strategy_id, url, outcome}` and the route is left out of the public API reference (`scripts/generate_public_openapi.py` EXCLUDED). Still in the route list |
| `POST nexus/verify` | `nexus().verify` | response read for `status`, `risk_score`, `safety_checks`, `verification_result_id`, `duration_ms` as well (VerifyResponse) |
| `POST webgrph/crawl-extract` | `webgrph().startCrawlExtract`, `crawlExtract` | new (`modules/webgrph/crawl_extract_router.py`) |
| `GET webgrph/crawl-extract/{job_id}` | `getCrawlExtract`, `waitForCrawlExtract` | new |
| `GET webgrph/crawl-extract/{job_id}/results` | `getCrawlExtractResults`, `crawlExtractAllResults` | new: `limit` (1–1000), `cursor`, `shape`, `page_type`, `kind` |
| `GET webgrph/crawl-extract/{job_id}/pages` | `getCrawlExtractPages` | new: `limit`, `offset`, `status` |
| `GET webgrph/crawl-extract/{job_id}/export` | `exportCrawlExtract`, `downloadCrawlExtract` | new: `format` (json, ndjson, csv), `shape`, `page_type`, `kind`; streamed |
| `POST webgrph/crawl-extract/{job_id}/cancel` | `cancelCrawlExtract` | new |
| `GET batch-jobs/{batch_job_id}/export` | `client.exportBatchJob`, `downloadBatchJob` | new: `format`; streamed (`kernel/batch_export_router.py`) |

## 0.5.0 → 0.6.0

Checked against kobe-scraper 1c74de2b. No routes added or removed (`src/test/resources/routes.tsv` unchanged); request fields added:

| Call | Java method | 0.6.0 |
|---|---|---|
| `POST kolektr/extract`, `extract/html` | `kolektr().extract(url, ExtractOptions)`, `extractHtml(html, url, schema, itemSelector)` | `schema_spec.item_selector`; fields' `attribute` and `type` (`ExtractSchema`) (`modules/kolektr/router.py` `SchemaSpec`) |
| `GET webgrph/crawl/{id}/pages` | `webgrph().getCrawlPages(crawlId, cursor, limit, includeGrouping)`, `waitForCrawl(..., includeGrouping)` | `include_grouping`; `limit` checked 1–1000 (`modules/webgrph/router.py` `get_crawl_pages`) |
| any metered call | — | 409 `concurrent_limit` adds `active_requests` (`kernel/gateway/dependencies.py` `hold_work_slot`): `ConcurrencyLimitException.getActiveRequests()` |

## 0.4.1 → 0.5.0

Checked against kobe-scraper e5f15f7d (`src/kobe_scraper/modules/*/router.py`, `kernel/sync_handoff.py`). Every route below is in `src/test/resources/routes.tsv`; `LiveRoutesTest` (which now also scans `requestList`, `requestBytes` and `requestText`) and `RouteMappingTest` check the SDK's calls. Path values are percent-encoded (`HttpTransport.seg`).

| Call | Java method | 0.5.0 |
|---|---|---|
| `GET handoff/{job_id}` | `client.getHandoff`, `client.waitForHandoff` | new: public (`kernel/sync_handoff.py:158-174`) |
| `GET skanyr/resources` | `skanyr().listResources` | new; list |
| `GET skanyr/resources/{id}` | `skanyr().getResource` | new |
| `GET skanyr/extractions/{hash}/text` | `skanyr().getExtractionText` | new; plain text |
| `GET skanyr/extractions/{hash}/structure` | `skanyr().getExtractionStructure` | new |
| `POST skanyr/sites/{id}/export` | `skanyr().exportSite` | new; ZIP bytes |
| `GET skanyr/sites/{id}/diff`, `/findings`, `/graph`, `/graph/stats`, `/graph/subgraph/{rid}`, `/search`, `/snapshots`, `/technologies`, `/technology-evidence`, `/timeline`, `/timeline/{snap}` | `diff`, `getFindings`, `getGraph`, `getGraphStats`, `getSubgraph`, `searchSite`, `listSnapshots`, `getTechnologies`, `getTechnologyEvidence`, `getTimeline`, `getTimelineSnapshot` | new |
| `GET skanyr/sites`, `/sites/{id}/resources`, `/sites/{id}/apis` | `listSites`, `getSiteResources`, `getSiteApis` | return lists (`siteResources`, `siteApis` deprecated) |
| `PATCH skanyr/sites/{id}` | `skanyr().updateSite` | renamed from `setSitePolicy` (kept, deprecated) |
| `POST skanyr/sites/from-crawl/{id}` | `skanyr().siteFromCrawl` | renamed from `createSiteFromCrawl` (kept, deprecated) |
| `POST skanyr/search` | `skanyr().search(..., mimeType)` | `mime_type` |
| `POST fetchyr/auth-chain/{id}/resume-credentials`, `/resume-mfa` | `resumeAuthChainCredentials`, `resumeAuthChainMfa` | new |
| `POST fetchyr/multi-site-workflows` | `createMultiSiteWorkflow` | `description`, `dependencies`, `global_config` |
| `GET fetchyr/workflows` | `listWorkflows(page, pageSize)` | `page`, `page_size` |
| `GET kolektr/jobs` | `listJobs(page, limit, statusFilter)` | `page`, `limit`, `status_filter` |
| `GET kolektr/scrapers` | `listScrapers(page, pageSize, isTemplate)` | `page`, `page_size`, `is_template` |
| `GET kolektr/content` | `listContent(page, pageSize, search)` | `page`, `page_size`, `search` |
| `GET/POST kolektr/api-data/{api_endpoint:path}[/paginated, /extract-all]` | `getApiData`, `getApiDataPaginated`, `extractAllApiData` | endpoint percent-encoded; `endpoint_hash`, `max_records` |
| `POST kolektr/extract`, `extract/html` | `kolektr().extract(url, ExtractOptions)`, `extractHtml` | shorthand schema converted to `{fields: [...]}`; `level`, `options`, `pipeline_id` |
| `POST nexus/reason` | `nexus().reason(queryType, parameters)` | `{query_type, parameters: [str]}` |
| `POST webgrph/crawl` | `webgrph().startCrawl/crawl(url, CrawlOptions)` | `scope`, `budget`, `capture_mode` |
| `POST webgrph/reader-view` | `readerView(url, crawlId, sessionArtifactId)` | `session_artifact_id` |
| `GET webgrph/sessions` | `listSessions(activeOnly)` | always sends `active_only` (the API defaults to true) |
| `GET webgrph/crawl/{id}/events`, `GET evadr/jobs/{id}/events` | `crawlStream`, `fetchStream` | pipeline-event fields (`core/pipeline/models.py`); Evadr's polled events `{type, job_id, status, tier_used, artifact_id, error}` |
| `POST parlyr/chat` | `parlyr().chat`, `chatStream` | events `{type, content, data, actions, timestamp}` until `end` |

## 0.3.0 → 0.4.0

Checked against kobe-scraper's routers (`src/kobe_scraper/modules/*/router.py`, `kernel/sync_handoff.py`); `src/test/resources/routes.tsv` updated to match and `LiveRoutesTest` keeps the SDK to it.

| Call | 0.4.0 |
|---|---|
| `POST kolektr/extract` | follows a 202 hand-off (`@hands_off_after_limit("kolektr.extract")`) |
| `POST fetchyr/authenticate` | follows a 202 hand-off |
| `POST fetchyr/form/detect` | follows a 202 hand-off |
| `POST fetchyr/form/fill` | follows a 202 hand-off |
| `POST fetchyr/mfa/detect` | follows a 202 hand-off |
| `POST nexus/analyze` | follows a 202 hand-off |
| `POST nexus/synthesize` | follows a 202 hand-off |
| `POST nexus/execute` | follows a 202 hand-off; reads `execution_result_id` (the route and `nexus().execute` were removed after 0.6.0) |
| `POST evadr/fetch` | follows its 202 via the same follower (`poll_url` = `evadr/jobs/{id}`) |
| `GET handoff/{job_id}` | new: the poll route of a hand-off (`poll_url`); not called directly |
| `POST kolektr/jobs` | removed (route removed) |
| `nexus/recommendations/*` (13 calls) | removed (routes removed) |
| `GET kolektr/jobs/{id}/progress`, `…/progress/summary`, `…/progress/events`, `…/progress/latest` | removed (routes removed, kobe-scraper d7d25134) |
| `GET kolektr/progress/phases`, `…/phases/{name}`, `…/phases/{name}/steps`, `GET kolektr/progress/summary` | removed (routes removed) |
| `GET kolektr/pipeline/{id}/stream`, `…/events` | removed (routes removed) |
| `GET webgrph/analytics/job-trends`, `…/error-summary` | removed (routes removed) |
| `GET evadr/profiles` | removed (route removed); `GET evadr/vendors` stays |
| `GET webgrph/analytics/dashboard/summary`, `…/content/discovery-patterns`, `…/scraping/efficiency-metrics`, `…/site-maps/trends`, `…/users/behavior-insights` | removed from the SDK in 0.4.0 as dashboard-only. The API has since removed the routes too: kobe-scraper 6bd19e9b has no `modules/webgrph/analytics_router.py` and routes.tsv no longer lists them |

The fixture also drops the standalone `recommendations/*` routes, which `api/app.py` no longer mounts.

The 0.2.0 → 0.3.0 table below no longer lists the 18 calls removed in 0.4.0 (its counts are as of 0.3.0).

## 0.2.0 → 0.3.0

Checked against the backend's route list at kobe-scraper 4fb33ea4 (module routers mounted as `kernel/bootstrap.py` does), copied to `src/test/resources/routes.tsv`; `LiveRoutesTest.everySdkCallIsALiveRoute` keeps it so. Paths are relative to `/api/v1/organizations/{organization_id}/`.

**Counts:** fixed (fields or behaviour) 17, already right 78, fixed (path) 15, removed 15 (of 125 calls in 0.2.0).

| 0.2.0 call | Class | 0.3.0 |
|---|---|---|
| `POST evadr/fetch` | matches; behaviour fixed | 202 hand-off followed to the job result |
| `POST evadr/fetch/async` | matches a live route | — |
| `POST evadr/fetch/stream` | route removed | `evadr().fetchStream`: POST evadr/fetch/async, then GET evadr/jobs/{id}/events |
| `POST evadr/analyze` | matches a live route | — |
| `POST evadr/scan` | wrong fields | wrong fields: takes url only |
| `GET evadr/jobs/%s` | matches a live route | — |
| `GET evadr/jobs/%s/events` | matches; behaviour fixed | SSE: now a stream (`evadr().jobEvents`) |
| `GET evadr/vendors` | matches a live route | — |
| `GET evadr/proxies` | matches a live route | — |
| `POST evadr/proxies` | matches a live route | — |
| `DELETE evadr/proxies/%s` | matches a live route | — |
| `POST fetchyr/login` | route removed | `fetchyr().authenticate`: POST fetchyr/authenticate {credential_name, target_url} |
| `POST fetchyr/fetch` | route removed | removed; use Evadr fetch with session_artifact_id |
| `POST fetchyr/workflows` | wrong fields | wrong fields: url removed; description, workflow_type; response id |
| `POST fetchyr/workflows/%s/execute` | wrong fields | wrong fields: target_url required; response result |
| `GET fetchyr/workflows/%s/executions/%s` | matches a live route | — |
| `POST fetchyr/forms/detect` | wrong path | POST fetchyr/form/detect |
| `POST fetchyr/mfa/detect` | matches a live route | — |
| `POST fetchyr/mfa/submit` | route removed | `fetchyr().resolveMfa`: POST fetchyr/mfa-queue/{id}/resolve {resolution} |
| `POST fetchyr/account/credentials` | matches a live route | — |
| `GET fetchyr/account/credentials` | matches a live route | — |
| `DELETE fetchyr/account/credentials/%s` | matches a live route | — |
| `GET fetchyr/sessions` | matches a live route | — |
| `DELETE fetchyr/sessions/%s` | matches a live route | — |
| `POST fetchyr/form/fill` | wrong fields | wrong fields: submit removed |
| `GET fetchyr/mfa-queue` | matches; behaviour fixed | array response (was dropped): under items |
| `GET fetchyr/mfa/challenges/%s` | matches a live route | — |
| `GET fetchyr/mfa/statistics/%s` | matches a live route | — |
| `GET fetchyr/workflows` | matches a live route | — |
| `GET fetchyr/workflows/%s` | matches a live route | — |
| `PATCH fetchyr/workflows/%s` | matches a live route | — |
| `DELETE fetchyr/workflows/%s` | matches a live route | — |
| `GET fetchyr/workflows/%s/statistics` | matches a live route | — |
| `POST fetchyr/multi-site-workflows` | wrong fields | wrong fields: name required |
| `POST fetchyr/deduplication/check` | wrong fields | wrong fields: url (+content_hash, session_id); response is_duplicate |
| `POST fetchyr/deduplication/sessions` | matches a live route | — |
| `GET fetchyr/deduplication/sessions/active` | matches a live route | — |
| `GET fetchyr/deduplication/sessions/%s` | matches a live route | — |
| `GET fetchyr/deduplication/sessions/%s/statistics` | matches a live route | — |
| `GET fetchyr/deduplication/statistics/%s` | matches a live route | — |
| `POST kolektr/page` | wrong path | `kolektr().extract`: POST kolektr/extract (schema_spec) |
| `POST kolektr/extract-html` | wrong path | POST kolektr/extract/html (schema_spec) |
| `GET kolektr/api-data/%s` | matches a live route | — |
| `GET kolektr/api-data/%s/paginated` | matches a live route | — |
| `POST kolektr/api-data/%s/extract-all` | matches a live route | — |
| `GET kolektr/content` | matches a live route | — |
| `GET kolektr/content/%s` | matches a live route | — |
| `DELETE kolektr/content/%s` | matches a live route | — |
| `GET kolektr/jobs` | matches a live route | — |
| `POST kolektr/jobs` | matches a live route | — |
| `GET kolektr/jobs/%s` | matches a live route | — |
| `GET kolektr/extraction-jobs/%s/status` | matches a live route | — |
| `GET kolektr/scrapers` | matches a live route | — |
| `POST kolektr/scrapers` | matches a live route | — |
| `GET kolektr/scrapers/%s` | matches a live route | — |
| `PATCH kolektr/scrapers/%s` | matches a live route | — |
| `DELETE kolektr/scrapers/%s` | matches a live route | — |
| `POST nexus/analyze` | wrong fields | wrong fields: html required; response fields |
| `POST nexus/synthesize` | wrong fields | wrong fields: url, html, goal (not perception_id) |
| `POST nexus/verify` | matches; behaviour fixed | response fields: verified, safety_score |
| `POST nexus/execute` | matches; behaviour fixed | response fields; options (route and method removed after 0.6.0) |
| `POST nexus/knowledge` | matches; behaviour fixed | response fields: patterns, total_patterns (method removed after 0.6.0: the route's body changed) |
| `POST nexus/reason` | matches a live route | — |
| `POST nexus/recommendations/analyze` | matches a live route | — |
| `GET nexus/recommendations/applications` | matches a live route | — |
| `GET nexus/recommendations/cache/statistics` | matches a live route | — |
| `POST nexus/recommendations/cache/cleanup` | matches a live route | — |
| `POST nexus/recommendations/cache/invalidate` | matches a live route | — |
| `GET nexus/recommendations/hooks/status` | matches a live route | — |
| `POST nexus/recommendations/hooks/%s/enable` | matches a live route | — |
| `POST nexus/recommendations/hooks/%s/disable` | matches a live route | — |
| `POST nexus/recommendations/preferences` | matches a live route | — |
| `GET nexus/recommendations/preferences/%s` | matches a live route | — |
| `PUT nexus/recommendations/preferences/%s` | matches a live route | — |
| `DELETE nexus/recommendations/preferences/%s` | matches a live route | — |
| `GET nexus/recommendations/statistics` | matches a live route | — |
| `POST parlyr/parse` | matches a live route | — |
| `POST parlyr/chat` | matches a live route | — |
| `POST parlyr/chat` | matches a live route | — |
| `DELETE parlyr/chat/%s` | matches a live route | — |
| `POST skanyr/discover` | route removed | removed (no live route) |
| `POST skanyr/discover/stream` | route removed | removed (no live route) |
| `GET skanyr/discover/%s` | route removed | removed (no live route) |
| `GET skanyr/discover/%s/events` | route removed | removed (no live route) |
| `POST skanyr/analyze-bundle` | route removed | removed (no live route) |
| `POST skanyr/discover-page/live` | route removed | removed (no live route) |
| `GET skanyr/detected-apis` | wrong path | moved to Webgrph: GET webgrph/detected-apis |
| `POST skanyr/hierarchy` | route removed | removed (no live route) |
| `POST skanyr/expand-node` | route removed | removed (no live route) |
| `POST skanyr/reader-view` | wrong path | moved to Webgrph: POST webgrph/reader-view |
| `POST skanyr/retry` | route removed | removed (no live route) |
| `GET skanyr/health` | route removed | removed (no live route) |
| `GET skanyr/sessions` | wrong path | moved to Webgrph: GET webgrph/sessions |
| `POST skanyr/sessions` | wrong path | moved to Webgrph: POST webgrph/sessions |
| `GET skanyr/sessions/%s` | wrong path | moved to Webgrph: GET webgrph/sessions/{id} |
| `DELETE skanyr/sessions/%s` | wrong path | moved to Webgrph: DELETE webgrph/sessions/{id} |
| `POST skanyr/sessions/%s/end` | wrong path | moved to Webgrph: POST webgrph/sessions/{id}/end |
| `PATCH skanyr/sessions/%s/job` | wrong path | moved to Webgrph: PATCH webgrph/sessions/{id}/job?job_id= |
| `GET skanyr/api-map/%s` | route removed | removed (no live route) |
| `GET skanyr/jobs/%s` | route removed | removed (no live route) |
| `POST webgrph/crawl` | matches; behaviour fixed | answers 202; `webgrph().crawl` now waits and reads pages by cursor; limit/offset removed |
| `POST webgrph/crawl/stream` | route removed | `webgrph().crawlStream`: POST webgrph/crawl, then GET webgrph/crawl/{id}/events |
| `GET webgrph/crawl/%s` | matches a live route | — |
| `GET webgrph/crawl/%s/events` | matches; behaviour fixed | SSE: now a stream (`webgrph().crawlEvents`) |
| `GET webgrph/crawl/%s/pages` | matches; behaviour fixed | cursor/limit params |
| `GET webgrph/hierarchy/%s` | route removed | removed (pages: GET webgrph/crawl/{id}/pages) |
| `GET webgrph/jobs/%s` | route removed | removed (status: GET webgrph/crawl/{id}) |
