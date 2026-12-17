# Changelog

All notable changes to the KLOAKD Java SDK will be documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).
This project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.9.0] — Unreleased

### Added
- `client.browser()`: browser sessions (`open`, `get`, `step`, `close`;
  kobe-scraper `api/v1/browser_sessions.py`). `open` waits for a browser
  still starting and keeps the `connect_url` of a `cdp(true)` session.
- `client.browser().page(url, options)` returns a `KloakdPage`
  (`AutoCloseable`) with the common calls of a Playwright `Page`:
  `navigate`/`goTo`, `click`, `fill`, `type`, `press`, `selectOption`,
  `scroll`, `waitForTimeout`, `goBack`, `reload`, `title`, `url`, `text`,
  `screenshot`, `observe`, `keyboard().press`, `close`. Selectors are
  Playwright selectors, sent as the step's `selector` (needs the API of
  17 Dec 2026 or later); `BrowserNamespace.ref(n)` is element `n` of the
  last look.
- `BrowserStepException` (a step that could not be done) and
  `ApprovalRequiredException` (a step that pays or deletes waits for a
  person; `getApprovalId()`).

## [0.8.1] — 2026-12-10

From the end-to-end test against the live API of 10 December 2026.

### Added
- `client.whoami()` (`GET /api/v1/auth/whoami`): the organisation the key
  acts for (`WhoAmI`: `organizationId`, `organizationSlug`,
  `organizationName`, `planTier`, `entitledModules`, `credential`, `raw`).
- `client.usage()` (`GET activity/usage`): the billing period's data use
  (`Usage`: `gbUsed`, `gbLimit`, `gbRemaining`, `gbPct`,
  `topupGbRemaining`, `allowed`, `reason`, `byKindBytes`, `periods`, `raw`).
- `Kloakd.builder().apiKey(key).buildFromApiKey()`: a client for the key's
  organisation, asked of whoami, so no organisation id is needed;
  `client.organizationId()` names it. The whoami request is sent without
  `X-Kloakd-Organization`. `HttpTransport.getRoot(path)` and
  `HttpTransport.organizationId()`.

### Fixed
- README: `totalPages()` counts every page the crawl found, fetched or not.
- README: batch `fields` are a request to the AI extractor, which names
  the fields itself; exact fields need the extraction config's selectors.

## [0.8.0] — 2026-12-09

### Security: a hand-off is polled only on the base URL's origin (GAP-SEC-37)

- `HttpTransport.resolveUrl` (used by `followHandOff`) throws
  `PollUrlRefusedException` (code `poll_url_refused`, `getPollUrl()`,
  `getAllowedOrigin()`) when a 202's `poll_url` resolves to another origin
  (scheme, host or port; `//host` included) or is not a valid URI, before
  any poll; the API key is not sent there. Before, a full `http(s)` URL was
  polled as it was, with the API key. The API sends a path, which is followed
  on the base URL as before.

### Added: Fetchyr's 503 when no crawler ran the task (29 November 2026; GAP-SDK-34)

For kobe-scraper f947fdc9 and later (`modules/fetchyr/router.py`
`_not_run`, GAP-R1W-453).

- `CrawlerTaskNotRunException`, a subclass of `ApiException` (503,
  `getCode()` `crawler_task_not_run`): `fetchyr().authenticate`,
  `detectForms` and `fillForm` throw it when the task did not run to its
  end on a crawler. `getReason()` is the API's `detail.reason`
  (`no_crawler_free`, `episode_overran`, `episode_task_failed` or
  `not_run`) and `getMessage()` its `detail.message`. Not retried (a
  `POST`). A 503 whose `detail` is a string is still an `ApiException`
  with that text.

### Added: batch list by status (28 November 2026; GAP-SDK-32)

For kobe-scraper main fdc554a4 and later (`kernel/jobs_runs_router.py`
`list_batch_jobs`). `ROUTES.md` lists the routes.

- `listBatchJobs(int page, int pageSize, List<String> statuses)`: only
  batches in these states (`pending`, `running`, `paused`, `completed`,
  `failed`, `cancelled`, `held_quota`), sent as the repeated `status` query
  parameter; null or empty sends none. `total` then counts the matching
  batches. A state the API does not know is an `ApiException` (422).
  `listBatchJobs(int, int)` is kept and sends no state.

### Changed: crawl data docs (28 November 2026; GAP-SDK-33)

- `CrawlResult.resourceBytes()` and `ResourceCounts` docs: the crawl's
  status also counts `outside_pages`, the crawl's requests that belong to no
  page (robots.txt, sitemaps, API probes); a `PageNode`'s own
  `resourceBytes()` never has it. The map is read whole, so the key was
  already passed through.
- `CrawlEstimate.Site.probeError` docs: it says why the probe found less,
  for example that the sitemap could not be read within the probe's 12 s
  and no page of it was counted (which does not mean the site has none).

### API changes seen through the SDK (no SDK code changed)

- `POST batch-jobs` checks its body: a body that is not an object, or
  `urls` that is not a list, is an `ApiException` 422 with FastAPI's
  validation list in `detail` (kobe-scraper fdc554a4, `BatchJobCreate`,
  GAP-BATCH-12). An empty `urls` list is still 422 with the sentence
  `urls must be a non-empty list`.
- Evadr and Fetchyr answer an unexpected failure with a fixed text, never
  its cause (kobe-scraper `modules/evadr/router.py:319`,
  `modules/fetchyr/router.py:31`; GAP-SEC-63): a failed `evadr().fetch` is
  an `UpstreamException` whose message is `Fetch failed`. A fetch that used
  up the organisation's data allowance while it ran is now a
  `QuotaExceededException` (429 `gb_exhausted`), not a 502 whose text
  began `Fetch failed: gb_exhausted`.

### Added: crawl resource counts (28 November 2026; GAP-SDK-31)

For kobe-scraper main 3ea9db55 (`modules/webgrph/router.py:112-113`,
`:197-198`). `ROUTES.md` lists the routes.

- `CrawlResult.resourceBytes()` and `blockedRequests()` (two new record
  components; the earlier constructors are kept), `PageNode.resourceBytes()`
  and `blockedRequests()` (read from `metadata`), and `ResourceCounts.from`:
  maps of request category to number, null when the API reports none.
- `continueCrawl` and `continueCrawlExtract` docs: pages an earlier part did
  not get are asked for again, and each attempt uses data.
- `ExtractOptions` `level` docs: with no level, a Level 1 run that falls
  short moves to Level 2 once, which uses more data.
- `listJobs`, `listContent`, `listScrapers` docs: page sizes 1 to 100, `page`
  from 1 (the API answers 422 outside them).

### Added: robots.txt acknowledgement (GAP-DOC-35)

Against kobe-scraper `core/compliance/robots.py` (`RobotsAcknowledgementField`,
`stop_detail`, `unavailable`).

- `robotsAcknowledgedHosts` (sent as `robots_acknowledged_hosts`, only when
  non-empty) on `FetchOptions`, `ExtractOptions`, `CrawlOptions`,
  `CrawlContinueOptions`, `UnifiedScrapeOptions` and `BatchJobOptions`, and as
  a last argument in new overloads of `evadr().scan`, `evadr().profile`,
  `kolektr().extractAllApiData` (a repeated query parameter),
  `webgrph().mapSite`, `webgrph().readerView`, `skanyr().sync`,
  `parlyr().chat` and `parlyr().chatStream`. `client.crawl` sends the crawl's
  hosts with each page's fetch and extract. A continue with only hosts set
  sends a body with them alone.
- `RobotsDisallowedException` (409 `ROBOTS_DISALLOWED`; extends
  `ApiException`): `getReason()`, `getHost()`, `getRule()`, `getUrl()`,
  `getRedirectedFrom()`, `getTermsVersion()`, `getAcknowledgeField()`,
  `isUnreadable()`, and `fromDetail(map, message)` for a chat `error` event.
  Not retried; the SDK never acknowledges on its own.
- `RobotsCheckUnavailableException` (503 `ROBOTS_CHECK_UNAVAILABLE`; extends
  `ApiException`): `getReason()`, `getHost()`, `getRetryAfter()`. Retried on
  any method after `Retry-After`, as `billing_unavailable` is.
- `RobotsExitsRefusedException` (the same 503 with reason `exits_refused`;
  extends `RobotsCheckUnavailableException`): not retried.

### Changed
- `FetchOptions`, `ExtractOptions`, `CrawlOptions`, `CrawlContinueOptions`,
  `UnifiedScrapeOptions` and `BatchJobOptions` have a new last record
  component `robotsAcknowledgedHosts`; the previous canonical constructors are
  kept. These answers were `ApiException` before and are now its subclasses.

Written against the crawl-estimate API contract of 14 November 2026
(sections 1–4); the backend routes are being built to it in parallel.

### Added
- `webgrph().estimateCrawl(url[, maxDepth, maxPages | CrawlOptions])` (`POST
  webgrph/crawl/estimate`) and `estimateCrawlExtract(url[, CrawlOptions,
  extract])` (`POST webgrph/crawl-extract/estimate`) return a `CrawlEstimate`:
  `mode`, `url`, `maxDepth`, `maxPages`, `planLimits`, `clamped`, `site`,
  `estPages`, `willHitPageCap`, `timeBudgetS`, `estDurationS`, `estGb`,
  `gbRemaining`, `willExhaustQuota`, `warning`, `explanation`. The body is the
  one the job route takes. Not metered.
- `webgrph().continueCrawl(crawlId, CrawlContinueOptions)` sends
  `{max_pages?, max_depth?}`; `continueCrawl(crawlId)` and empty options
  still send no body.
- `webgrph().continueCrawlExtract(jobId[, CrawlContinueOptions])` (`POST
  webgrph/crawl-extract/{job_id}/continue`).
- `CrawlTiming.from(status)` reads `time_budget_s`, `elapsed_s` and
  `est_remaining_s` from a status map (for a crawl-extract job).

### Changed
- `CrawlResult` has new components `timeBudgetS`, `elapsedS` and
  `estRemainingS`, read from the crawl's status (null until reported). The
  0.7.0 nineteen-argument and 0.6.0 ten-argument constructors are kept.
- `LiveRoutesTest` also reads `src/test/resources/routes-contract-2026-11-14.tsv`,
  the three routes of the contract that are not yet in the generated
  `routes.tsv`.

### Cost control (contract of 15 November 2026)

Written against the cost-control contract of 15 November 2026 (sections 1–5
and 8); the backend is being built to it in parallel.

#### Added
- `CrawlOptions` gains `includeResources`, `maxDataMb`, `estimateId`,
  `costAcknowledged`, `urls` and `includePaths` (builder methods, and
  `acknowledge(estimate)` for the estimate's id with `costAcknowledged(true)`).
  `startCrawl`, `crawl`, `startCrawlExtract` and `crawlExtract` send each one
  when set (`cost_acknowledged` only when true). The estimates send only
  `include_resources` of these.
- `ResourceTypes`: the five page extras (`images`, `media`, `fonts`,
  `stylesheets`, `tracking`), off by default on every browser route, and
  `ALL`. With capture mode `visual` a crawl includes images and stylesheets
  automatically.
- `FetchOptions.includeResources` (sent as `include_resources` by
  `evadr().fetch`, `POST evadr/fetch`, and by `startFetchJob`, `fetchAsync`
  and `fetchStream`, `POST evadr/fetch/async`, only when set),
  `ExtractOptions.includeResources` (sent by `kolektr().extract`, `POST
  kolektr/extract`, only when set) and `kolektr().extractHtml(html, url,
  schema, itemSelector, includeResources)` (`POST kolektr/extract/html`).
  Their previous constructors and overloads are kept, and calls without it
  send exactly what they sent before.
- `CrawlEstimate.includeResourcesLocked` (`include_resources_locked`): the
  extras that cannot be turned off (capture mode `visual` locks images and
  stylesheets); `includeResources` is the effective set. The estimates send
  `capture_mode` when `CrawlOptions.captureMode` is set.
- `continueCrawlExtract` is documented against the built route: 202 with
  `limits`, `links` and, when known, `time_budget_s`, `elapsed_s` and
  `max_data_mb` (read with `CrawlTiming.from` and `CrawlDataUse.from`); 409
  `continue_needs_more_pages`, `continue_needs_more_data`, `not_continuable`,
  `already_continuing`; 422 `continue_cannot_lower`. The note that it might
  answer 501 is gone.
- `CrawlContinueOptions.maxDataMb` (`max_data_mb` on both continue routes).
- `CrawlEstimate` gains `includeResources`, `data` (`DataUse`: `source`,
  `perPageMb`, `totalMb`, `totalMbAllResources`, `savingMb` as `DataRange`
  `{low?, typical, high}`, `byCategoryMbPerPage`, `savingByCategoryMb`),
  `shareOfRemaining`, `consentRequired`, `risks`, `suggestedMaxDataMb` and
  `estimateId`. Null (or false, or an empty `risks`) from an API without them.
- `CrawlResult` gains `dataUsedMb`, `maxDataMb` and `includeResources`;
  `CrawlDataUse.from(status)` reads them from a crawl-extract status map.
  `WebgrphNamespace.DATA_LIMIT` is the new `partial_reason` `data_limit`.
- `webgrph().mapSite(url[, maxUrls])` (`POST webgrph/map`) returns a
  `SiteMap` with its `branches` tree (`SiteMap.Branch`).
- `client.getArtifact(id)` (`GET artifacts/{artifact_id}`, `Artifact`:
  `id`, `type` (`FETCHED_CONTENT` or `DEGRADED_FETCHED_CONTENT`), `url`,
  `createdAt`, `sizeBytes`, `contentType`, `finalUrl`, `statusCode`,
  `verified`, `contentUrl`) and `client.downloadArtifact(id)` (`GET
  artifacts/{artifact_id}/content`, the page's HTML bytes). 404 `Artifact
  not found`, 403 for the wrong organisation, 422 for an id that is not a
  UUID.
- `CostAcknowledgementRequiredException` (an `ApiException`) for 409
  `cost_acknowledgement_required`.

#### Changed
- `CrawlOptions`, `CrawlContinueOptions`, `CrawlEstimate` and `CrawlResult`
  have new record components; their previous canonical constructors are kept.
- `LiveRoutesTest` also reads `src/test/resources/routes-contract-2026-11-15.tsv`
  (the three new routes).

## [0.7.0] — 2026-11-12

Checked against kobe-scraper main 6bd19e9b; the batch and unified scrape
methods and the route list are of integration/2026-11-12b (228857dc).
**Breaking**: two methods and
two records are removed, and two values the API never sent are no longer
filled in (see Fixed), so this release is 0.7.0. `ROUTES.md` lists the
routes.

### Fixed
- `webgrph().startCrawl(...)`: `CrawlResult.status()` is now null. `POST
  webgrph/crawl` answers with no status; the SDK read a field that is not
  there.
- `webgrph().waitForCrawl(...)`: `CrawlResult.url()` is no longer read from
  the status answer, which has no URL. It is the URL passed to `crawl(url,
  ...)`, and null on a result waited for by ID.
- The crawl waits (`webgrph().crawl`, `waitForCrawl`, `crawlAll`,
  `client.crawl`) and the crawl-extract waits (`waitForCrawlExtract`,
  `crawlExtract`) stop when the API holds the work for quota (`held_quota`)
  and return it. Before, they polled a held crawl until the timeout and
  threw `JobTimeoutException`.
- `ExportDownload.jobStatus()` is documented as it is: set for a
  crawl-extract export, null for a batch export (which sends no
  `X-Job-Status`).

### Changed
- `CrawlResult` has new components `isPartial`, `partialReason`, `resumable`,
  `pagesDiscovered`, `pagesFetched`, `pagesUnfetched`, `errorCode`, `message`
  and `held`. For a held crawl `held()` is true, `status()` is `held_quota`,
  `success()` is false, `error()` is null, `message()` is the API's text and
  `pages()` is empty. The 0.6.0 ten-argument constructor is kept.
- `SiteCrawlResult` has new components `crawlId`, `status`, `message` and
  `held`; `client.crawl` returns a held crawl with no pages fetched. The
  0.6.0 eight-argument constructor is kept.
- `waitForCrawlExtract` and `crawlExtract` return a copy of the status map
  with a `held` key (true or false) added by the SDK.
- `ExtractionResult` has new components `level`, `levelReason` and
  `loginOptions` (null when the API sends none). The 0.6.0 eleven-argument
  constructor is kept.
- `SavedExport` has a new component `crawl`. The five-argument constructor
  is kept.
- Code that matches these records with record patterns, or calls their
  canonical constructors, must be updated.
- `src/test/resources/routes.tsv` is the route list of kobe-scraper
  integration/2026-11-12b (228857dc): 280 routes. The API removed its 12
  `performance/...` routes; the SDK called none.
- Version 0.7.0 (`pom.xml`, `HttpTransport.SDK_VERSION`, so `User-Agent:
  kloakd-sdk-java/0.7.0` and `X-Kloakd-SDK: java/0.7.0`).

### Removed
- `nexus().execute(...)` (both overloads) and `NexusExecuteResult`: the API
  removed `POST nexus/execute`; the call could only fail.
- `nexus().knowledge(...)` and `NexusKnowledgeResult`: the route now takes
  `{strategy_id, url, outcome}` (the old `{execution_result_id}` body is
  refused) and is not part of the public API reference.

### Added
- `webgrph().waitForCrawl(crawlId)`: wait for a crawl by its ID with the
  default interval (3 s) and timeout (60 min).
- `webgrph().continueCrawl(crawlId)` and `CrawlContinueResult`: continue a
  crawl that stopped at its time budget (`POST
  webgrph/crawl/{crawl_id}/continue`). 409 (`ApiException`) when it cannot
  be continued.
- `WebgrphNamespace.HELD_QUOTA` and
  `WebgrphNamespace.isCrawlExtractHeld(status)`.
- `ExportDownload.crawl()` and `SavedExport.crawl()` (`ExportCrawl`): the
  crawl-extract export's `X-Crawl-*` headers (status, partial, partial
  reason, pages discovered, fetched and unfetched, cancelled, root
  unfetched). Null when the API sent none, as for a batch export.
- Login sessions (`fetchyr()`): `startLoginSession(targetUrl)`,
  `startLoginSession(targetUrl, LoginSessionOptions)`, `getSession(artifactId)`
  and `resumeSession(artifactId)`, with `LoginSession`, `LoginSessionOptions`
  and `SessionStatus`.
- `nexus().reason(queryType, parameters, perceptionId, timeoutSecs)`: sends
  `timeout_secs` when set.
- Batch jobs (`Kloakd`): `createBatchJob(urls)`, `createBatchJob(urls,
  BatchJobOptions)`, `getBatchJob`, `listBatchJobs()`, `listBatchJobs(page,
  pageSize)`, `getBatchJobResults(id)`, `getBatchJobResults(id, limit,
  offset)`, `pauseBatchJob`, `resumeBatchJob`, `cancelBatchJob`. A control
  the batch's state does not allow is a 409 `ApiException` with `getCode()`
  `invalid_batch_transition`; repeating a control answers the batch as it
  is; a resume or a create that could not be queued is a 503 `ApiException`
  with `getCode()` `dispatch_failed` and is not retried. Records `BatchJob`,
  `BatchJobsPage`, `BatchJobItem`, `BatchJobResults`, `BatchJobOptions`.
- Unified scrape (`Kloakd`): `unifiedScrape(url)`, `unifiedScrape(url,
  UnifiedScrapeOptions)` (`POST scraping/unified`, a 202 hand-off is
  followed) and `getUnifiedScrape(jobId)`. Records `UnifiedScrapeOptions`,
  `UnifiedScrapeResult`, `UnifiedScrapeStatus`, `UnifiedScrapeProgress`,
  `UnifiedEscalation`.
- `ConcurrencyLimitException.getActiveCrawls()` is also filled from the
  batch limit's 409 (`createBatchJob`, `resumeBatchJob`), which sends the
  count as `active_batches`.
- `PageNode.fetchStatus()` and `fetchError()` (from the node's metadata).
- Crawl, extract and download in one job (`webgrph()`):
  `startCrawlExtract`, `crawlExtract`, `getCrawlExtract`,
  `waitForCrawlExtract`, `getCrawlExtractResults`, `crawlExtractAllResults`,
  `getCrawlExtractPages`, `exportCrawlExtract` (stream),
  `downloadCrawlExtract` (file), `cancelCrawlExtract`. The JSON answers are
  maps, as for `getCrawlStatus`. New `ExportDownload` (the body as an
  `InputStream`, `contentType()`, `filename()`, `jobStatus()`) and
  `SavedExport`. A `limit` outside 0–1000 or a `format` other than `json`,
  `ndjson` or `csv` throws `IllegalArgumentException` before the request.
- `client.exportBatchJob` and `client.downloadBatchJob`: a batch job's
  results as json, ndjson or csv.
- `NexusVerifyResult.status()`, `riskScore()`, `safetyChecks()`,
  `verificationResultId()`, `durationMs()` (new record components; the 0.6.0
  four-argument constructor is kept).
- `HttpTransport.download(path, params)`: a GET whose body is handed on
  unread. An error status is thrown (and retried) as for any GET; the
  request timeout covers the wait for the headers, not the body.

## [0.6.0] — 2026-11-03

Support for the API changes deployed on 2 November 2026, checked against
kobe-scraper 1c74de2b (deployed code 0bb0c6b5). No breaking changes: every
0.5.0 call compiles and sends the same request. `mvn --batch-mode clean
verify -Dgpg.skip` (JDK 21): 224 tests, line coverage 0.93, branch 0.81.

### Added
- Kolektr item selector (GAP-API-11): `schema_spec.item_selector` makes one
  record per element it matches, each field read inside that element
  (`modules/kolektr/router.py` `SchemaSpec`, `core/extraction/item_records.py`).
  - `ExtractSchema`: a typed schema (`fields` of `ExtractSchema.Field(name,
    selector, attribute, type)`, `itemSelector`, `pagination`, `maxPages`,
    `outputFormat`) with a builder (`field`, `listField`, `itemSelector`) and
    `toMap()` for the `schema(...)` / `extractSchema(...)` options. `build()`
    rejects a blank item selector, an item selector with no fields and
    `maxPages` outside 1–100 (the API's 422s).
  - `ExtractOptions.itemSelector(...)` (new record component; the 0.5.0
    seven-argument constructor is kept): sent as `schema_spec.item_selector`
    with the shorthand or a full spec.
  - `kolektr().extractHtml(html, url, schema, itemSelector)`.
  - The shorthand map accepts an `"item_selector"` entry (string value),
    sent as the spec's `item_selector` instead of a field.
  - `KolektrNamespace.schemaSpec(schema, itemSelector)`.
- Crawl pages (GAP-API-9/10): `webgrph().getCrawlPages(crawlId, cursor,
  limit, includeGrouping)` and `waitForCrawl(crawlId, interval, timeout,
  includeGrouping)` send `include_grouping=true` to include the hierarchy's
  grouping folders; `PageNode.isGrouping()` reads `metadata.is_grouping`.
  `getCrawlPages` checks `limit` (1–1000, `MAX_PAGES_LIMIT`; 0 for the API's
  default of 100) and throws `IllegalArgumentException` outside it (the API
  answers 422).
- Work slots (GAP-BILL-13): `ConcurrencyLimitException.getActiveRequests()`
  (`active_requests`, the other calls holding a slot) and a five-argument
  constructor (the 0.5.0 one is kept).

### Changed
- Documentation: by default the pages route lists only fetched pages, and
  the crawl status's `total_pages` / `max_depth_reached` (`CrawlResult.totalPages`,
  `maxDepthReached`) count fetched pages only; the raw pages of a crawl's
  `pipeline_complete` event carry `is_grouping` and `crawl_parent_url`;
  a 409 `concurrent_limit` means every work slot is in use (Free 2, Starter 5,
  Pro 10, Pro+ 20, Developer 50, Enterprise 100) and is still never retried.
- Version 0.6.0 (`pom.xml`, `HttpTransport.SDK_VERSION`, so `User-Agent:
  kloakd-sdk-java/0.6.0` and `X-Kloakd-SDK: java/0.6.0`).

## [0.5.0] — 2026-10-28

The 0.5.0 fixes shared by the four KLOAKD SDKs, checked against kobe-scraper
e5f15f7d. `mvn --batch-mode clean verify -Dgpg.skip`: 211 tests, line
coverage 0.92, branch 0.80.

### Breaking changes
- `ChatTurn` is rebuilt from the events the API sends (`thinking`,
  `interpretation`, `progress`, `results`, `error`, `warning`,
  `auth_required`, `mfa_required`, `clarification`, `export_ready`, `text`,
  then `end`): `sessionId, intent, response, clarification, interpretation,
  results, warnings, errors, actions, events` and `ok()`. The old
  `confidence`, `tier`, `entities`, `requiresAction` and
  `clarificationNeeded` were never sent. `response` joins the `text` and
  `clarification` contents; `intent` is `interpretation.intent` (the API
  sends none today, so null). `error` events are collected in `errors()`.
- `ChatEvent` is `(type, content, data, actions, timestamp)` (was
  `(event, data)`; `event()` remains, deprecated). `chatStream` stops at `end`.
- `CrawlEvent` is removed: `webgrph().crawlStream` returns
  `Stream<PipelineEvent>` (`eventType, stageId, status, message,
  progressPct, metadata, error, sequence, ...`).
- `FetchEvent` is `(type, jobId, status, tierUsed, artifactId, error,
  pipelineEvent)` (was `type, tier, vendor, metadata`, which the API never sent).
- `FetchResult` and `ExtractionResult` gain `authRequired` and
  `discoveryId` (new record components).
- `evadr().fetchAsync(url, forceBrowser, useProxy, webhookUrl[, interval,
  timeout])` is removed: its 4th argument was the webhook while `fetch`'s is
  the session. Use `fetchAsync(url, FetchOptions)`.
- `CrawlOptions`: `extractSchema` is `Map<String, ?>` (it can hold a
  `fields` list); `outputFormat` is removed (never used); `scope`, `budget`,
  `captureMode` are added.
- `skanyr().listSites()` returns `List<Map<String, Object>>` (was a map
  with `items`).
- A 403 is `NotEntitledException` only for `not_entitled` and
  `tier_access_denied`; any other 403 is the new `ForbiddenException`.
  `NotEntitledException` now extends `ForbiddenException` (and so `ApiException`).
- POST, PUT and PATCH are no longer retried on 5xx (the work may have been
  done). GET, HEAD and DELETE are, and also on network errors.
- `webgrph().crawl` throws `JobTimeoutException` (code still
  `crawl_timeout`, `getJobId()` the crawl id) instead of a plain `ApiException`.
- `examples/Quickstart.java` is no longer in the jar (`dev.kloakd.examples`).

### Fixed
- Default timeout 100 s (was 30 s): above the API's 85 s synchronous wait,
  so a slow request receives its 202 hand-off. It applies per attempt.
- The extraction schema shorthand `{field: "css:selector"}` is sent as
  `{"fields": [{"name", "selector"}]}` (`kolektr().extract`, `extractHtml`,
  `client.crawl`); a full spec with `fields` is sent as given.
- `client.crawl` reports the crawl's own `success` and `error`, and throws
  billing and auth errors (`PaymentRequired`, `QuotaExceeded`,
  `BillingUnavailable`, `NotEntitled`, `Authentication`, `RateLimit`)
  instead of marking every page failed.
- `client.crawlStream` streams: each event is produced when it is read
  (it used to run the whole crawl first).
- `webgrph().listSessions(false)` sends `active_only=false` (the API
  defaults to true, so false was ignored).
- 429 `rate_limited` is retried on any method after `Retry-After`,
  `retry_after` or `reset_at` (waits over 60 s are thrown). The playground
  quota (`retry_after` 0, no reset) is not retried: `RateLimitException`
  has `isQuotaExhausted()`, `getQuotaUsed()`, `getQuotaLimit()`, `getUpgradeUrl()`.
- 503 `billing_unavailable` is retried on any method.
- A non-JSON error body is the exception's message; a 422's `detail[]`
  becomes `loc: msg; ...`.
- Path values are percent-encoded, including the API endpoint URL of
  `kolektr/api-data/{api_endpoint:path}`.
- SSE: several `data:` lines are joined, comments skipped, and a read error
  is thrown instead of ending the stream silently; closing the stream closes
  the connection.

### Added
- `User-Agent: kloakd-sdk-java/0.5.0` on every request.
- `client.getHandoff(jobId)` and `client.waitForHandoff(jobId[, interval,
  timeout])` (`GET handoff/{job_id}`): resume after a `JobTimeoutException`.
  `webgrph().waitForCrawl(crawlId, ...)` does the same for a crawl.
- `ConcurrencyLimitException` for 409 `concurrent_limit`
  (`getConcurrentLimit`, `getActiveCrawls`, `getTier`).
- `NotEntitledException.getFeature()`, `getCurrentTier()`,
  `getRequiredTier()` (`tier_access_denied`); `QuotaExceededException.getTier()`.
- `FetchOptions` (`evadr().fetch/fetchAsync/startFetchJob/fetchStream(url, options)`),
  `ExtractOptions` (`kolektr().extract(url, options)`: `level`, `options`,
  `pipeline_id`), `CrawlOptions.Builder.buildAsSet()` and
  `webgrph().startCrawl/crawl(url, CrawlOptions)`.
- `nexus().reason(queryType, parameters[, perceptionId])`; `reason(Map)` is deprecated.
- Skanyr, as in the JS SDK: `updateSite`, `siteFromCrawl`, `exportSite`
  (ZIP bytes), `getSiteApis`, `getSiteResources`, `searchSite`,
  `getFindings`, `getTechnologies`, `getTechnologyEvidence`,
  `listSnapshots`, `getTimeline`, `getTimelineSnapshot`, `diff`,
  `getGraph`, `getGraphStats`, `getSubgraph`, `listResources`,
  `getResource`, `getExtractionText`, `getExtractionStructure`, and
  `search(..., mimeType)`. `setSitePolicy`, `createSiteFromCrawl`,
  `siteResources` and `siteApis` remain, deprecated.
- `fetchyr().resumeAuthChainCredentials` and `resumeAuthChainMfa`;
  `createMultiSiteWorkflow(name, sites, description, dependencies,
  globalConfig)` and `FetchyrNamespace.siteDependency(...)`.
- Paging: `kolektr().listJobs(page, limit, statusFilter)`,
  `listScrapers(page, pageSize, isTemplate)`, `listContent(page, pageSize,
  search)`, `fetchyr().listWorkflows(page, pageSize)`; api-data
  `endpointHash` and `maxRecords`.
- `webgrph().readerView(url, crawlId, sessionArtifactId)`.
- README: a Gradle snippet, retries, resuming hand-offs, schemas, chat.

## [0.4.1] — 2026-10-28

The 0.4.0 code, published. 0.4.0's upload was refused by Maven Central
("Bundle has content that does NOT have a .pom file: dev/kloakd/kloakd-sdk"):
central-publishing-maven-plugin 0.5.0 left an artifact-level file in the
bundle. The plugin is now 0.12.0. No API changes.

## [0.4.0] — 2026-10-28

0.3.1 never reached Maven Central either: its release build stopped at the
JaCoCo check (line coverage 0.63 of the 0.75 required). 0.4.0 measures 0.86
line, 0.73 branch under the same `mvn --batch-mode clean verify`.

### Added
- Every route that can hand a request off as a job is followed: past about
  85 s the API answers 202 with `job_id` and `poll_url`
  (`/api/v1/organizations/{id}/handoff/{job_id}`), and the SDK polls it and
  returns the same typed result as a direct answer. Covers
  `kolektr().extract` (and the deprecated `page`), `fetchyr().authenticate`,
  `detectForms`, `fillForm`, `detectMfa`, `nexus().analyze`, `synthesize`,
  `execute`, as well as `evadr().fetch`, which now shares the one follower
  (`HttpTransport.postFollowing` / `followHandOff`) and follows its own
  `poll_url` (`evadr/jobs/{id}`).
- Polling waits `pollInterval` before the first poll, then 1.5 times longer
  each time, at most 15 s; it stops at `pollTimeout`. Defaults 3 s / 15 min,
  set per client with `Kloakd.builder().pollInterval(...)` and
  `.pollTimeout(...)`; `evadr().fetch` keeps its per-call overload.
- `JobFailedException` (a failed job, or one the poll no longer finds: results
  are kept for an hour) and `JobTimeoutException`, with `getJobId()`. Both
  extend `ApiException` and keep the codes `job_failed` / `job_timeout` that
  0.3 threw.
- `NexusExecuteResult.executionResultId()` (`execution_result_id`): the id to
  pass to `nexus().knowledge(...)`.

### Removed (breaking)
- The Nexus recommendation methods, whose routes the API removed (they
  returned invented results): `recommendAnalyze`,
  `listRecommendationApplications`, `getCacheStatistics`, `cleanupCache`,
  `invalidateCache`, `getHooksStatus`, `enableHook`, `disableHook`,
  `createPreference`, `getPreferences`, `updatePreference`,
  `deletePreference`, `getRecommendationStatistics`.
- `kolektr().createJob` (`POST kolektr/jobs`, removed for the same reason).
  `listJobs` and `getJob` remain.
- Kolektr's job-progress, phase and pipeline methods, whose routes the API
  removed (they answered fixed values for any id): `getJobProgress`,
  `getJobProgressSummary`, `getJobProgressEvents`, `getJobProgressLatest`,
  `listProgressPhases`, `getProgressPhase`, `getProgressPhaseSteps`,
  `getProgressSummary`, `getPipelineStream`, `getPipelineEvents`.
- `webgrph().getJobTrends` and `getErrorSummary` (routes removed).
- `evadr().listProfiles` (`GET evadr/profiles`, route removed);
  `listVendors` remains.
- `webgrph().getDashboardSummary`, `getDiscoveryPatterns`,
  `getEfficiencyMetrics`, `getSiteMappingTrends`, `getUserBehaviorInsights`:
  their routes still exist but serve the KLOAKD dashboard only and are not
  part of the public API.

### Changed
- `NexusExecuteResult` gains a seventh component (`executionResultId`); code
  calling its constructor directly must pass it.
- `client.crawl` and `crawlStream` share one per-page fetch-and-extract step
  (behaviour unchanged).

## [0.3.1] — 2026-10-28

The 0.3.0 release build stopped at its Javadoc step (`@param hasMore` on
`ExtractionResult`, a field the record does not have), so 0.3.0 never reached
Maven Central. 0.3.1 is 0.3.0 with that comment corrected.

## [0.3.0] — 2026-10-27

Every call now targets a live API route (`ROUTES.md`; `LiveRoutesTest`
checks each call against `src/test/resources/routes.tsv`). Of 125 calls in
0.2.0, 78 were right, 32 had a wrong path, fields or behaviour, and 15 had
no live route.

### Added
- `evadr().fetch` follows a hand-off: past about 85 s the API answers 202
  with a job; the SDK polls `evadr/jobs/{id}` and returns the job's result
  (overload with poll interval and timeout; defaults 3 s / 15 min).
- `PaymentRequiredException` (402), `QuotaExceededException` (429
  `gb_exhausted`, not retried), `BillingUnavailableException` (503
  `billing_unavailable`, honours `Retry-After`); `KloakdException.getCode()`
  carries the API's error word.
- `evadr().startFetchJob`, `followJob`, `jobEvents` (stream), `profile`;
  `webgrph().startCrawl`, `crawlEvents` (stream), `getCrawlPages(id, cursor,
  limit)`, `cancelCrawl`, and the session, detected-API and reader-view
  methods (moved from Skanyr); `fetchyr().authenticate`, `resolveMfa`,
  `resumeExecution`, `discoverAuthChain`, `getAuthChainStatus`;
  `kolektr().extract`; Skanyr's site API (`listSites`, `createSiteFromCrawl`,
  `getSite`, `setSitePolicy`, `deleteSite`, `siteResources`, `siteApis`,
  `sync`, `search`, `extract`).

### Changed (breaking)
- `webgrph().crawl` waits for the crawl and returns every page, read by
  cursor (no limit/offset); `CrawlResult` gains `status`, loses `hasMore`;
  `PageNode` follows the API's node.
- `evadr().fetchAsync` starts a job and completes with its result (it parsed
  the job acknowledgement as a page); `fetchStream` streams the job's events;
  `scan(url)` takes the URL only.
- `fetchyr().createWorkflow(name, steps[, description, workflowType])`;
  `executeWorkflow(id, targetUrl[, sessionArtifactId, inputData])`;
  `fillForm` loses `submit`; `createMultiSiteWorkflow(name, sites)`;
  `checkDuplicates` → `checkDuplicate(url, contentHash, sessionId)`; result
  records follow the API's fields.
- `kolektr().page` → `extract` (`page(url)` remains, deprecated); the schema is
  sent as `schema_spec`; `pageAll` removed (extraction is not paginated);
  `extractHtml` posts to `kolektr/extract/html`.
- `nexus().analyze(url, html[, constraints])`; `synthesize(url, html, goal)`;
  result records follow the API.
- A JSON array response is returned as `{"items": [...]}` (it was dropped).

### Removed (no live route)
- `fetchyr().login` (use `storeCredentials` + `authenticate`),
  `fetchyr().fetch` (use `evadr().fetch` with a session artifact),
  `fetchyr().submitMfa`; `FetchyrResult`, `MfaResult`.
- `webgrph().getHierarchy`, `getJob`; `evadr().getJobEvents` (now `jobEvents`).
- Skanyr's discovery API (`discover`, `discoverAll`, `discoverStream`,
  `analyzeBundle`, `hierarchy`, `expandNode`, `retry`, `health`, `getApiMap`,
  `getJob`, `getDiscovery*`); `DiscoverResult`, `DiscoverEvent`, `ApiEndpoint`.

## [0.2.0] — 2026-05-13

### Added
- Full API coverage for all kernel module operations across 7 modules
- **Transport**: `put()` and `patch()` methods for full CRUD HTTP support
- **EvadrNamespace**: `scan`, `getJob`, `getJobEvents`, `listVendors`, `listProfiles`, `listProxies`, `deleteProxy`
- **FetchyrNamespace**: `storeCredentials`, `listCredentials`, `deleteCredentials`, `listSessions`, `terminateSession`, `fillForm`, `listMfaChallenges`, `getMfaChallenge`, `getMfaStatistics`, `listWorkflows`, `getWorkflow`, `updateWorkflow`, `deleteWorkflow`, `getWorkflowStatistics`, `createMultiSiteWorkflow`, `createDedupSession`, `listDedupSessions`, `getDedupSession`, `getDedupSessionStatistics`, `getDedupDomainStatistics`
- **KolektrNamespace**: `getApiData`, `getApiDataPaginated`, `extractAllApiData`, `listContent`, `getContent`, `deleteContent`, `listJobs`, `createJob`, `getJob`, `getJobStatus`, `getJobProgress`, `getJobProgressEvents`, `getJobProgressLatest`, `getJobProgressSummary`, `getPipelineEvents`, `getPipelineStream`, `listProgressPhases`, `getProgressPhase`, `getProgressPhaseSteps`, `getProgressSummary`, `listScrapers`, `createScraper`, `getScraper`, `updateScraper`, `deleteScraper`
- **NexusNamespace**: `reason`, `recommendAnalyze`, `listRecommendationApplications`, `getCacheStatistics`, `cleanupCache`, `invalidateCache`, `getHooksStatus`, `enableHook`, `disableHook`, `createPreference`, `getPreferences`, `updatePreference`, `deletePreference`, `getRecommendationStatistics`
- **SkanyrNamespace**: `getDiscovery`, `getDiscoveryEvents`, `analyzeBundle`, `discoverPageLive`, `detectedApis`, `hierarchy`, `expandNode`, `readerView`, `retry`, `health`, `listSessions`, `saveSession`, `getSession`, `deleteSession`, `endSession`, `updateSessionJob`
- **WebgrphNamespace**: `getCrawlStatus`, `getCrawlEvents`, `getCrawlPages`, `getDashboardSummary`, `getErrorSummary`, `getJobTrends`, `getDiscoveryPatterns`, `getEfficiencyMetrics`, `getSiteMappingTrends`, `getUserBehaviorInsights`

### Changed
- `checkDuplicates` endpoint corrected to `fetchyr/deduplication/check`

## [0.1.0] — 2026-04-09

### Added

- **`Kloakd` client** — builder pattern with `apiKey`, `organizationId`, `baseUrl`, `timeout`, `maxRetries` configuration
- **`EvadrNamespace`** — `fetch`, `fetchAsync`, `fetchStream`, `analyze`, `storeProxy`
- **`WebgrphNamespace`** — `crawl`, `crawlAll`, `crawlStream`, `getHierarchy`, `getJob`
- **`SkanyrNamespace`** — `discover`, `discoverAll`, `discoverStream`, `getApiMap`, `getJob`
- **`NexusNamespace`** — `analyze`, `synthesize`, `verify`, `execute`, `knowledge`
- **`ParlyrNamespace`** — `parse`, `chat`, `chatStream`, `deleteSession`
- **`FetchyrNamespace`** — `login`, `fetch`, `createWorkflow`, `executeWorkflow`, `getExecution`, `detectForms`, `detectMfa`, `submitMfa`, `checkDuplicates`
- **`KolektrNamespace`** — `page`, `pageAll`, `extractHtml`
- **`HttpTransport`** — synchronous `HttpClient.send()` with exponential backoff retry, `CompletableFuture` async variant, SSE `Stream<T>` via line-iterator
- **Per-request timeout** — every `HttpRequest` carries the configured timeout, preventing indefinite blocking
- **Error hierarchy** — `KloakdException` → `AuthenticationException` (401), `NotEntitledException` (403), `RateLimitException` (429), `UpstreamException` (502), `ApiException` (other 4xx/5xx)
- **Model records** — all API responses as Java records: `FetchResult`, `FetchEvent`, `AnalyzeResult`, `CrawlResult`, `CrawlEvent`, `PageNode`, `DiscoverResult`, `DiscoverEvent`, `ApiEndpoint`, `NexusAnalyzeResult`, `NexusSynthesisResult`, `NexusVerifyResult`, `NexusExecuteResult`, `NexusKnowledgeResult`, `ParseResult`, `ChatTurn`, `ChatEvent`, `SessionResult`, `FetchyrResult`, `WorkflowResult`, `ExecutionResult`, `FormDetectionResult`, `MfaDetectionResult`, `MfaResult`, `DeduplicationResult`, `ExtractionResult`
- **Quickstart example** — `src/main/java/dev/kloakd/examples/Quickstart.java`
- **67 JUnit 5 tests** — covering all namespaces, transport retry/backoff, error mapping, SSE streaming, pagination
- **Coverage** — 88.7% line · 70.7% branch · 96.2% method (JaCoCo 0.8.12, thresholds 75% line / 60% branch enforced in `mvn verify`)
