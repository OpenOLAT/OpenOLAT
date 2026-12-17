# OpenOlat Architecture Knowledge Base

> Compressed reference for developers working with Claude Code on the OpenOlat codebase.
> Covers release 21.2.0 and the 21.3.0 changes so far (updated 2026-12-17). For full documentation see `doc/openolat-architecture.md` and `doc/openolat-architecture.html` ("doc §N" refers to their section numbers).
> The `openolat-dev` skill lives in `.claude/skills/openolat-dev/`.
> Markers: `**New in 21.3.0:**` / `**Changed in 21.3.0:**` = only on the 21.3 code line (master), not on the 21.2 branch. `**New in 21.2.0:**` / `**Changed in 21.2.0:**` = since the 21.2 code line, not on the 21.1 branch. `**New in 21.1.0:**` / `**Changed in 21.1.0:**` = since the 21.1 code line, not on 21.0.x. Items without a marker also exist on 21.0.x.

## 1. Core Concepts

**Server-centric architecture.** All UI state lives on the server. No client-side framework. Browser receives HTML fragments via AJAX. The component tree is a server-side object graph.

**Session-per-request.** Each HTTP request gets its own Hibernate `EntityManager` via `ThreadLocal`. Framework commits after dispatch. Between requests, all entities are detached.

**Synchronized window.** Each browser tab is a `Window` object. All dispatches to a window are synchronized — prevents race conditions from double-click or concurrent requests.

**Stack (21.2.0):** Java 25 target, Tomcat 11.0, Spring 7.0.11, Hibernate 7.4.17, Infinispan 16.3.2, CXF 4.2.4, Jackson 2.23.0, LangChain4j 1.24.1, Log4j2 2.26.1, Velocity 2.5, Quartz 2.5.2, Apache HttpClient 5.6.5, POI 6.0.0, MCP Java SDK 2.2.0, Micrometer 1.18.0. Databases PostgreSQL and Oracle. Maxima CAS and Nashorn are removed. **Changed in 21.2.0:** MySQL is removed (OO-10013); HttpClient 5 replaces HttpClient 4.5 (OO-9341).

## 2. Request Flow

```
Browser → web.xml (filters SameSiteCookieFilter, RestApiLoginFilter, McpAuthFilter, HeadersFilter)
  /raw/*     → StaticServlet (JS, CSS, images, themes; URLs via StaticMediaDispatcher.getStaticURI())
  /restapi/* → CXFServlet (JAX-RS) behind RestApiLoginFilter
  /mcp       → McpEndpointServlet behind McpAuthFilter (New in 21.2.0, MCP server)
  /ws/notifications → OpenOLATWebSocket (New in 21.2.0, WebSocket push)
  /rss/*, /ical/* → PersonalRSSServlet, ICalServlet
  /*         → OpenOLATServlet → Dispatcher by URL prefix:
     /auth/   → AuthenticatedDispatcher (main app)
     /dmz/    → DMZDispatcher (login, registration)
     /url/    → RESTDispatcher (external deep links)
     /lti/    → LTI13Dispatcher
     /bigbluebutton/, /teams/, /certificate/, /badge/, /catalog/, ... (dispatcherContext.xml)
     /m/      → MapperDispatcher      ┐ added in code by
     /g/      → GlobalMapperRegistry  │ OpenOLATServlet.init(),
     /webdav/ → WebDAVDispatcher      ┘ not in dispatcherContext.xml
     ContentDomainNavigation first: navigations on the content domain → 302 or session-free page to the main domain

Dispatchers for crawlers and machines (robots, sitemap, LTI, metrics) return false from
isSessionRequired(HttpServletRequest): OpenOLATServlet creates no HTTP session for them.

Within AuthenticatedDispatcher:
  Window.dispatchRequest() → find Component by dispatch ID → component.dispatchRequest()
  → fires Event to controller → controller.event() → business logic → dirty flags
  → RENDER: traverse tree, render dirty components → JSON response with HTML fragments
```

**Critical rule:** During rendering, all business logic must be complete. No DB access during render phase (by convention — the connection is technically open but must not be used).

## 3. Controller Hierarchy

```
Controller (interface)
  DefaultController          : base, event dispatch, dispose lifecycle, DISPOSE_LOCK
    BasicController          : adds VelocityContainer, listenTo(), mappers, WindowControl
      FormBasicController    : adds FlexiForm: initForm/validate/formOK/formInnerEvent
```

`FormLayoutContainer` is a `FormItem` container, not a controller. Controllers are autowired by the framework: `@Autowired` fields work in controllers.

**Controller communication:**
- Child → Parent: `fireEvent(ureq, Event.DONE_EVENT)` — parent receives in `event(ureq, Controller, Event)`
- Component → Controller: button clicks etc. — received in `event(ureq, Component, Event)`
- Cross-session: `EventBus.fireEventToListenersOf(MultiUserEvent, OLATResourceable)`

**Lifecycle:** `listenTo(childCtrl)` registers for events AND ensures automatic disposal. `removeAsListenerAndDispose(ctrl)` for replacement. Override `doDispose()` for manual cleanup (EventBus, locks, heavy refs).

## 4. Component Model

Every visible UI element is a `Component`. Components render themselves via `ComponentRenderer`. The tree has:
- `VelocityContainer` — renders `.html` Velocity template, children accessed via `$r.render("name")`
- `Panel` / `StackedPanel` / `BreadcrumbedStackedPanel`: swappable content, stacks, drill-down
- `Link`: clickable element (button or link); `MenuTree` for trees; `RatingComponent`, `EmptyState`
- `FormItem` — FlexiForm elements (TextElement, SingleSelection, etc.)

**New in 21.1.0:** `FactSheet` (`FactSheetFactory`: title, `Fact` rows, footer links), `Sections` (`SectionsFactory`: titled collapsible sections), `ComponentList` (components in order, no template).

`UrlComponent` / `UrlElement`: read-only URL with copy button and optional QR code.

**New in 21.2.0:** `OverviewNavigation` (`OverviewNavigationFactory`: link groups on a start page, OO-10039), `FigureCards` (`FigureCardsFactory`: key-figure cards, OO-9955). `ProgressBar` is one component for bar, radial and pie with segments and markers (`ProgressBarFactory`, OO-10053).

**Dirty flag mechanism:** When a component changes, `setDirty(true)` propagates up the tree. Only dirty subtrees are re-rendered in AJAX responses.

## 5. FlexiForm System

Two-phase: `initForm()` builds the form structure, then `validateFormLogic()` + `formOK()` handle submission.

Key form items: `TextElement`, `TextAreaElement`, `RichTextElement`, `SingleSelection` (dropdown/radio), `MultipleSelectionElement` (checkboxes), `DateChooser`, `RelativeDateElement` (`addRelativeDateElement(..., RelativeDateContext)`), `ObjectSelectionElement` (`ObjectSelectionSource` with `ObjectOptionGroup`; `IdentitySelectionSource` for users), `FileElement`, `StaticTextElement`, `FormToggle`, `FormLink`.

Layout containers (`FormLayoutContainer.FormLayout`, 13 types): `createDefaultFormLayout()` (3:9, also `_6_6`, `_9_3`, `_2_10`), `createHorizontalFormLayout()`, `createVerticalFormLayout()`, `createTwoColsFormLayout()` / `uifactory.addTwoColumnsFormLayout()`, `createPanelFormLayout()`, `createInlineFormLayout()`, `createInputGroupLayout()`, `createTableCondensedLayout()`, `createButtonLayout()`, `createBareBoneFormLayout()`, `createCustomFormLayout(name, trans, page)` (no enum constant).

**New in 21.1.0:**
- `FormSection` (§8): `uifactory.addFormSection(name, title, layout, FormSection.Level.TITLE|SUB_TITLE)`, `setCollapsible()`, `setCollapsed()`, then `setPersistedStatusId(ureq, id)` (state in GUI prefs). Add items into the section.
- `SearchElement` (§8): `uifactory.addSearchElement(name, SearchVariant.DEFAULT|LARGE|TYPEAHEAD, layout)` or `addSearchElement(name, listProvider, usess, layout)`. Fires `SearchFormEvent` (`SEARCH`, `RESET`); does not mark the form dirty.
- `FormItem.setLabelIconCss("o_icon o_icon_locked")`: icon next to the label, visual cue only.
- `$r.sectionHeader(id, title, subTitle, collapsible, expanded)` in templates.

`TagSelection` (`addTagSelection()`) replaced `TextBoxListElement`. `UrlElement` (`addUrlElement()`).

**New in 21.2.0:**
- `RepeatableFieldGroupController` + `RepeatableFieldGroupDelegate`: rows of the same fields with add, duplicate, remove (OO-9889).
- `uifactory.addProgressBar(name, label, layout)` (`ProgressBarItem`). `MemoryElement` is removed (OO-10053).
- `ColorPickerElement` uses the sets of `ColorService` (`ColorSet.M`); `color.list`/`color.default` removed (OO-9993).
- `$r.sectionHeader(id, title, headingLevel, collapsible, expanded)`: heading level 2 to 6 (OO-10143).

## 6. FlexiTable

Data-driven table component with server-side sorting, filtering, pagination.

Pattern: Define columns enum implementing `FlexiSortableColumnDef`, create `DefaultFlexiTableDataModel<Row>` subclass, add `FlexiTableElement` via `uifactory.addTableElement()`.

- Default sort: `FlexiTableSortOptions.setDefaultOrderBy(new SortKey(...))` + `tableEl.setSortSettings(options)`
- Sort button (split button, toolbar): shown only with `fromColumnModel=true` or a `FlexiTableSort` list. Menu = list entries (area 1, combined criteria) + divider + sortable columns (area 2, added by the framework). Header of the sorted column has `aria-sort`
- Empty state: `tableEl.setEmptyStateConfig(EmptyStateConfig.builder()...build())`
- Filters: `setFilters(true, List<FlexiTableExtendedFilter>, customPresets, alwaysExpanded)`; filter tabs `setFilterTabs()`
- Preferences: `setAndLoadPersistedPreferences(ureq, id)`. **Changed in 21.2.0:** they also store the shown filter buttons by position; change the ID (`-v2`) when you reorder or remove filters (OO-10083)
- Cell renderers: `TextFlexiCellRenderer`, `DateFlexiCellRenderer`, `StaticFlexiCellRenderer`, `BooleanCellRenderer`, `CSSIconFlexiCellRenderer`, `TreeNodeFlexiCellRenderer`, `ActionsCellRenderer`; **New in 21.1.0:** `TranslateCellRenderer`; **Changed in 21.2.0:** `ProgressBarCellRenderer` (bar, radial, pie) replaces `ProgressRadialCellRenderer`
- Renderer types: `classic`, `custom` (Velocity card layout), `external` (`setExternalRenderer()`), `verticalTimeLine`
- **New in 21.3.0:** the table announces to screen readers by itself (§30): result count or empty state, page, sort order, selected rows. Do not announce them again; after a search outside the table that changes its rows call `tableEl.announceResult()`

**Changed in 21.1.0:** The table search field is a `SearchElement` (`getSearchEl()`). `setSearchEnabled(ListProvider, UserSession)` uses the typeahead variant.

## 7. Event System

| Scope | Mechanism | Example |
|-------|-----------|---------|
| Component → owning Controller | `event(ureq, Component, Event)` | Button click |
| Child Controller → Parent | `fireEvent()` / `event(ureq, Controller, Event)` | Dialog result |
| Form lifecycle | `formOK()`, `formCancelled()`, `formInnerEvent()` | Form submission |
| Cross-session (cluster) | `EventBus` + `MultiUserEvent` | Course change notification |

EventBus: register with `OLATResourceable` key, fire to all listeners of that resource, works across cluster nodes. **Must deregister in `doDispose()`.**

## 8. Velocity Templating

Templates in `_content/` directory, colocated with controller package. Access via `$r` helper object:
- `$r.render("componentName")` — render child component (safe)
- `$r.translate("key")` — i18n translation
- `$r.escapeHtml($var)` — **MUST use for user text** (XSS prevention)
- `$r.contextHelpWithWrapper("page")` — help link
- `$r.getId("elementId")` — scoped HTML ID
- `$r.staticLink("path")` — versioned static resource URL
- `$r.screenreaderOnly("text")` — `<span class="sr-only">`

**XSS rule:** `$r.render()` is safe. `$myVar` from `contextPut()` is NOT auto-escaped.

## 9. Database & Persistence

- `DBFactory.getInstance()` / `@Autowired DB dbInstance` → `getCurrentEntityManager()`
- All queries use JPQL with named parameters (never string concatenation)
- Entities in `src/main/resources/META-INF/persistence.xml` (447 classes)
- Use `join fetch` to prevent LazyInitializationException
- Bulk ops: `intermediateCommit()` every ~100 items (`DBImpl` warns above 500 accesses)
- Background jobs: must `commitAndCloseSession()` explicitly
- Connection pool: HikariCP. L2 cache: Infinispan.
- **New in 21.1.0:** `PersistenceHelper.extractBigDecimal(row, pos, default)` for aggregate columns

## 10. VFS (Virtual File System)

All file access through VFS, never direct filesystem. `bcroot/` is the physical storage root.

- `VFSContainer` = directory, `VFSLeaf` = file
- `VFSManager.olatRootContainer(path)`: resolve from bcroot; `resolveFile()`, `copyContent()`, `getRealPath()`, `findInheritedSecurityCallback()`
- `VFSContainer.isInPath(path)` rejects directory traversal
- Security callbacks control read/write/delete per container
- Metadata in `o_vfs_metadata` table. Versioning, quotas, trash handled transparently.
- HTTP delivery: `VFSMediaResource`

## 11. Spring & Configuration

- Hybrid: annotations (`@Service`, `@Autowired`) for new code, XML for legacy
- Main context: `src/main/java/org/olat/_spring/mainContext.xml` (imports 30 top-level contexts, which import the module `_spring/` contexts, plus a component scan)
- In controllers: `@Autowired` works (framework autowiring); `CoreSpringFactory.getImpl(MyManager.class)` in other non-Spring classes
- **Changed in 21.2.0:** `getImpl()` tries the bean name of the interface first (`MyManager` → `myManager`), else exactly one bean of the type; it no longer creates the other candidates, caches the name (OO-10099)
- Config: `olat.properties` (defaults) + `olat.local.properties` (overrides); admin changes persisted by `AbstractSpringModule` in `{userdata}/system/configuration/{FQCN}.properties`
- Feature toggles: extend `AbstractSpringModule`

## 12. i18n (Internationalization)

**Core classes:** `I18nModule` (config, language discovery), `I18nManager` (resolution, caching, property loading), `PackageTranslator` (per-controller translator).

**Files:** `_i18n/LocalStrings_XX.properties` colocated with UI package. Java `.properties` format (key=value, `#` comments, `\:` escapes colons).

**Resolution order** (per locale, with overlay checked first at each step):
1. Overlay of requested locale (e.g. `de__customizing`)
2. Requested locale (`de_CH`)
3. Fallback to language-only variant (`de_CH` → `de`)
4. Fallback to country-only variant
5. Overlay of default locale
6. Default locale (configurable, typically `en`)
7. Overlay of fallback locale
8. Fallback locale (hardcoded `en`)
9. Error / `NO_TRANSLATION_ERROR_PREFIX`

**Overlay:** `{userData}/customizing/lang/overlay/{package}/_i18n/LocalStrings_XX__customizing.properties` — customer-specific overrides, checked first at every resolution step.

**Cross-referencing translations (key → key):**
- **Same-package:** `$\:other.key` — resolves `other.key` from the same `.properties` file
- **Cross-package:** `$org.olat.other.package:other.key` or `${org.olat.other.package:other.key}` — resolves from a different package
- Resolution is recursive (up to 10 levels), handled by `resolveValuesInternalKeys()` using regex pattern `\$\{?([package]):([key])\}?`
- Resolved at load time when caching is enabled; at access time otherwise

**Fallback bundles:** `org.olat.core` (core fallback), `org.olat` (application fallback) — checked by `PackageTranslator` when key not found in primary bundle.

**Parameter substitution:** `{0}`, `{1}` etc. — processed by `java.text.MessageFormat`. Single quotes must be escaped as `''`.

**Gender strategy:** Written as `Benutzer{in}` in `.properties` files, converted at runtime to configured style per locale (star `*`, colon `:`, middleDot, slash, etc.). Configured via `I18nModule.GenderStrategy`.

**In Java:** `translate("key")` (in controllers), `translate("key", new String[]{arg})` with args.
**In templates:** `$r.translate("key")`, `$r.translate("key", $arg)`.

**Caching:** Controlled by `localization.cache` property. Production: on. Dev: off for live reloading. Cluster-aware via EventBus (`I18nReInitializeCachesEvent`).

**Stats (21.2.0):** 413 bundles with `LocalStrings_en.properties`, about 34,000 English keys, 31 language codes. About 2,000 cross-references.

**Terms:** `doc/i18n-translation-reference.yaml` (generated from the concept map in fxIntelligence, never edit by hand).

## 13. Theming

SASS-based. Themes in `src/main/webapp/static/themes/`. `light/` is the base theme (includes Bootstrap). Product themes override `_config.scss` variables only. Compiled via `compiletheme.sh`. Custom themes via `guiCustomThemePath`. Details: `doc/openolat-frontend.md`.

## 14. Scheduler & Background Tasks

Quartz for periodic tasks (no `@Scheduled`). Config: `schedulerContext.xml`, 5-thread pool. Base class: `JobWithDB` (auto commit/rollback). Cluster-singleton job: trigger references `myJob.${cluster.singleton.services}`, beans `myJob.enabled` (job class) and `myJob.disabled` (`DummyJob`). **Changed in 21.2.0:** `SpringBeanJobFactory` injects `@Autowired` fields into jobs (OO-10099). **New in 21.2.0:** `McpTokenCleanupJob` (daily 1:51).

Async execution: `TaskExecutorManager`, pool chosen by `TaskRunnable.Queue`: `standard` (default, 2 to 5 threads), `sequential` (1), `lowPriority` (2), `external` (2 to 5), `aiInteractive` (4), `aiBatch` (2). `AiTaskExecutorService` sizes the AI pools from `AiModule`. `LongRunnable` tasks persist in `o_ex_task` and survive a restart (section 26 below).

## 15. Caching

Infinispan via `Coordinator.getCacher().getCache(type, name)` → cache `type-name`. Configure it in `infinispan-config.xml`; an undeclared cache gets 10,000 entries and 15 min max idle. `put(key, value)` = reload, `update(key, value)` = changed data with cluster invalidation, `put(key, value, lifespan, maxIdleTime)` replaced the old `put(key, value, expirationTime)`. Invalidation: TTL, EventBus-driven, or manual via admin UI (`AllCachesController`).

## 16. Identity & Security Model

- `Identity` = authentication entity (key, login, status, user profile link). Status is an `Integer` constant: `STATUS_PERMANENT` 1, `STATUS_ACTIV` 2, `STATUS_LOGIN_DENIED` 101, `STATUS_PENDING` 102, `STATUS_INACTIVE` 103, `STATUS_DELETED` 199 (from 100 up invisible in searches)
- `Roles` = immutable session object with `RolesByOrganisation`; `OrganisationRoles` include `projectmanager`, `educationmanager`, `selectusmanager`
- `Organisation` = hierarchical tree, role assignments scoped per org
- `GroupRoles` used for course memberships (owner/coach/participant)
- `BaseSecurity` = primary service for identity management; resource grants via `GroupDAO.hasGrant(identity, permission, resource, role)`
- `UserImpl`: 78 `u_*` profile columns. **New in 21.1.0:** property `customerNumber` (`CustomerNumberPropertyHandler`)
- **New in 21.2.0:** `User.getLastModified()` (`o_user.lastmodified`): last change of a handled user property or of the identity status, set by the Hibernate listener `UserLastModifiedListener` and `BaseSecurityManager` (OO-10067)
- Password change: `UserSessionManager.invalidateSessions(identity, excludeSession)` signs off the other sessions on all nodes (`InvalidateSessionEvent`) and removes REST tokens (OO-9975)
- XSS: `OWASPAntiSamyXSSFilter` (implemented with the OWASP Java HTML Sanitizer, not AntiSamy) for HTML sanitization, `$r.escapeHtml()` for output, CSRF tokens on forms
- Security headers via `HeadersFilter` (switches in `CSPModule`): X-Frame-Options, X-Content-Type-Options, CSP (`CSPBuilder` + `CSPDirectiveProvider` beans), HSTS
- **New in 21.1.0:** Encrypt stored secrets with `AesGcmCipher.encrypt(key, value, aad)` (prefix `{aesgcm1}`), not `Encoder.Algorithm.aes`

## 17. AJAX & Poller

User interactions → AJAX POST → dispatch → render dirty components → JSON response with DOM replacements. Server-push via periodic polling (`AjaxController`): 5s initial interval, exponential decay, activity reset, 60min timeout. Dirty components from other users' actions (via EventBus) are picked up by the next poll.

**New in 21.2.0:** WebSocket push (OO-9839, `websocket.enabled`, default off). Endpoint `/ws/notifications?oow=<window>`; handshake checks `Origin` (`OriginValidator`: server and content domain), authenticated session and window, else close 1008. `AjaxController` holds a `WebSocketChannel` per socket (one send at a time, queue 32, no duplicates). Server sends `redraw` → browser polls at once; poller sends `ping`, expects `pong` within 15 s. In code: `setDirty(true)` then `getWindowBackOffice().requestImmediateRender()` (no-op without socket); `isWebSocketConnected()` to skip own refresh timers.

**Callouts (a11y):** see §30.

## 18. Business Path & Deep Linking

Serializable path like `[RepositoryEntry:123][CourseNode:456]` for bookmarks, deep links, session resumption. Controllers implement `Activateable2.activate(ureq, entries, state)` to restore navigation state. `NewControllerFactory` maps resource types to controller creators. Resume default `history.resume.enabled.default=none` (OO-9936).

## 19. Mapper Infrastructure

`Mapper` interface serves dynamic resources (images, files, JSON) via stable URLs.
- `/m/` = session-bound (MapperService), `/g/` = global (GlobalMapperRegistry)
- `registerMapper()` (non-cacheable), `registerCacheableMapper()` (stable URL, browser-cacheable)
- Auto-cleanup on controller dispose and session end; unknown mapper → 404

**Content domain (21.0):** `server.content.domainname` (differs from `server.domainname` → `Settings.isContentDomainNameEnabled()`). `registerSandboxedMapper(ureq, mapper)` returns a `MapperKey`; load `Settings.createContentServerURI() + key.getUrl() + "?token=" + key.getToken()` in an iframe. The one-time token copies identity, roles and locale into a content session (`UserSession.isContentDelivery()`): no X-Frame-Options, CSP `frame-ancestors` = main URI, cookie `SameSite=None; Partitioned`, REST calls 403 except the course DB. Parent sign-off invalidates the sandbox sessions. Reference: `IFrameDisplayController`, `ScormWrapperController`.

Content sessions never open business paths (forwarded to the default dispatcher, OO-9845). `ContentDomainNavigation` (OO-10045): top-level GET on the content domain → 302 to the main domain; frame or POST → session-free page `contentnav.js`; delivery paths unchanged. Links in delivered content: `b_registerContentLinkBridge()` (`iframe.js`) posts `olat-gotonode`/`olat-gototool`/`olat-gotopath` to the OpenOlat window; `o_initContentDomainBridge()` (`functions.js`) checks origin, descendant frame, user activation, ID pattern (OO-10015).

## 20. Upgrade Infrastructure (`org.olat.upgrade`)

Two-phase migration system for version upgrades:

1. **Database schema upgrades:** `DatabaseUpgradeManager` runs SQL ALTER scripts from `src/main/resources/database/{postgresql,oracle}/alter_*.sql` (e.g. `alter_21_1_x_to_21_2_0.sql`, registered as `DatabaseUpgrade` in `databaseUpgradeContext.xml`) early during Spring init, before modules start.
2. **Post-system-init upgrades** — `UpgradeManager` listens for `FrameworkStartedEvent`, then runs data migrations in a background thread via `TaskExecutorManager`. Can `@Autowired` any service.

Key classes: `OLATUpgrade` (base class), `UpgradeHistoryData` (persistent state), `UpgradesDefinitions` (ordered list in Spring XML). Registration in `org/olat/upgrade/_spring/upgradeContext.xml`. Naming: `OLATUpgrade_XX_Y_Z`, version constant `OLAT_XX.Y.Z`. Old table layouts: upgrade-private entities in `org.olat.upgrade.model`, registered in `persistence.xml`.

**Important:** Post-init upgrades run *after* all modules are initialized. Changes to `AbstractSpringModule` configs may need module re-initialization — the module's `init()` has already run with the old config.

**New in 21.1.0:** `OLATUpgrade_21_1_0` pattern for a new secure default: new instances get SSRF protection on; the upgrade switches it off on existing instances unless the key is set explicitly. It also adds `customerNumber` to customized user property contexts.

**New in 21.2.0:** `OLATUpgrade_21_2_0` tasks: `INITIALIZE USER COURSE ACTIVITY`, `MIGRATE COLOR VALUES`, `MIGRATE COLOR CATEGORIES` (old CSS classes → keys of `ColorSet.M`), `REPORT TASKS FAILED` (report `LongRunnable` tasks with unreadable XML → `failed`).

Pattern: idempotent sub-tasks tracked via `UpgradeHistoryData.setBooleanDataValue()`. Cluster-safe: only singleton node runs upgrades (`UpgradeManagerDummy` on other nodes).

State persisted in `olatdata/system/installed_upgrades.xml` and `installed_database_upgrades.xml`.

## 21. HTTP Client Service

All outbound HTTP requests **must** use `HttpClientService` (`org.olat.core.util.httpclient`). Never use `java.net.http.HttpClient`, other HTTP libraries, or instantiate Apache `HttpClient` directly.

**Changed in 21.1.0:** Every method takes a `ProtectionProfile` (OO-9310):
- `createHttpClient(profile)`, `createHttpClientBuilder(profile)`, `createThreadSafeHttpClient(redirect, profile)`, variants with `(host, port, user, password, ..., profile)` for basic auth
- `USER_PROVIDED` for URLs a user entered (feeds, calendars, external pages, LTI, video, Markdown images): only public addresses, else `FilteredHostException`. Allow lists `http.ssrf.allowed.addresses` / `http.ssrf.allowed.hosts`, switch `http.ssrf.protection.enabled`
- `CONFIGURED` for admin-configured URLs (AI providers, BigBlueButton, Opencast, OnlyOffice)
- Do not set a connection manager on a `USER_PROVIDED` builder (bypasses the DNS filter)

**Changed in 21.2.0:** Apache HttpClient 5 (`org.apache.hc.client5.http.impl.classic`, OO-9341). Use `httpClient.execute(request, response -> ...)` with `response.getCode()`. Timeouts and DNS filter are in the connection manager of each builder. A stream from a user URL that is not read to the end: `executeOpen(null, get, null)` + `CancellingInputStream.content(response, get)` (close cancels, no draining). The default redirect strategy follows all methods. REST tests use `RestConnection` on `java.net.http` (test code only).

- `@Autowired HttpClientService` in Spring beans and controllers
- Internally commits DB transaction before outbound call to free connection
- Config: `http.connect.timeout`, `http.connect.request.timeout`, `http.connect.socket.timeout` (all 30s default), `http.proxy.*`

## 22. REST API

- Resource: `restapi/` sub-package, `@Component` + `@Path` + `@Tag`, package listed in `restApiContext.xml`; check `getRoles(httpRequest)` first
- **New in 21.1.0:** Audit log `o_api_audit_log` (`ApiAuditResponseFilter`, `ApiAuditLogService`): writes, 401/403/429/5xx; secrets masked by `ApiAuditMasking`; retention job; properties `restapi.auditlog.*`. Access log `org.olat.restapi.access` with marker `Tracing.M_REST`
- Check roles in the affected organisation (`roles.hasRole(org, OrganisationRoles.usermanager)`), not over all organisations (OO-10138)
- **New in 21.1.0:** Rate limiting in `RestApiLoginFilter` (`restapi.ratelimit.*`, off by default): per identity or IP, 60 s window + parallel slots, `429` + `Retry-After`, headers `X-RateLimit-Limit/Remaining/Reset`. Reusable service `RequestRateLimiter` (`acquire()`/`release()` in finally, `check()`); counters per node
- **New in 21.2.0:** MCP server (`org.olat.mcp`, OO-9911, `mcp.enabled` default off): `/mcp` → `McpAuthFilter` (token `oomcp_...`, SHA-256 hash in `o_bs_authentication` provider `MCP`; grants via `McpProfile`, tables `o_mcp_profile*`; identity cache `McpManager-identity` per node, revalidated after 60 s, cleared by `McpProfileChangedEvent`; `mcp.ratelimit.*`) → `McpEndpointServlet` (MCP Java SDK, stateless, no HTTP session). Tools: `McpToolProvider` beans in `<module>.mcp`, same services and security callbacks as the UI. Audit `o_api_audit_log` channel `mcp`, settings per channel via `ApiAuditChannelSettings`. Details: `org/olat/mcp/package.md`
- **New in 21.2.0:** Learning resource selection: `RepositoryEntrySelectionController` in a `FooterModalController` (sticky footer), event `ReferencableEntriesSearchController.EVENT_REPOSITORY_ENTRY_SELECTED` (OO-7574)

## 23. AI Services (`org.olat.core.commons.services.ai`, doc §31)

Feature services (`AiMCQuestionService`, `AiImageDescriptionService`, `AiEssayGradingService`, `AiEssayGenerationService`) own the prompts; SPIs (`OpenAiSPI`, `AnthropicAiSPI`, `GenericAiSpiInstance`, `LocalOnnxSPI`) only build LangChain4j models. `AiModule` maps each `AiFeature` to provider and model. Pass an `AiUsageContext`; every call is logged in `o_ai_usage_log`. Details: `ai/package.md`.

**Changed in 21.2.0:** Essay grading prompt injection defence (OO-9938): `InjectionPreFilter` rejects before the call (`ai.essay.error.injection`), random boundary per call in `AiEssayGradingServiceImpl`, `GradingPlausibilityCheck` caps score and confidence after the call; chain in `EssayFormativeFeedbackService`.

**New in 21.1.0:** AI Act opt-out. Automatic features (`AiFeature.isUserControlled()`: essay grading, image description) run only if `AiUserPreferenceService.isActive(prefs, feature)`: feature on, and user choice `ON` or `DEFAULT` with `ai.feature.<type>.user.default=true`. Explicit AI buttons are not gated. `AiModule.PROTECTION_PROFILE` is `CONFIGURED`.

## 24. Wizards (doc §10)

`StepsMainRunController` (one root `Form`, buttons back/next/finish/cancel) runs a chain of `Step`s (`BasicStep`: `setNextStep()`, `getInitialPrevNextFinishConfig()` with `PrevNextFinishConfig.NEXT`, `BACK_NEXT`, `BACK_FINISH`...). Step controllers extend `StepFormBasicController`, share the root form, pass data via `StepsRunContext` (`addToRunContext()`), advance with `fireEvent(ureq, StepsEvent.ACTIVATE_NEXT)`. Only the finish `StepRunnerCallback` commits and returns `DONE_MODIFIED` / `DONE_UNCHANGED` (parent gets `CHANGED_EVENT` / `DONE_EVENT`). A step controller is recreated on every visit.

**New in 21.1.0:** `CachedRunContextController.of(runContext, key, rootForm, factory, listener)` keeps a sub-form alive across navigation; `release()` in `doDispose()` removes it as sub form listener so a hidden form does not block validation. The wizard propagates dirtiness only for its own navigation items (no full redraw per step event); `setFinishText()`.

## 25. Module Configuration (doc §20)

`AbstractSpringModule`: `afterPropertiesSet()` → load persisted file → `initDefaultProperties()` → `init()`. Saved values (`setXxxProperty(key, value, true)`) go to `{userdata}/system/configuration/{FQCN}.properties` (not `o_property`, which is `PropertyManager` for user/resource properties) and win over `olat.properties`. Save fires `PersistedPropertiesChangedEvent`; other nodes `loadPropertiesFromFile()`, all nodes call `initFromChangedProperties()`. `setSecretStringProperty()` skips the audit log; the `secured` constructor encrypts the file. Upgrades run after `init()` and must use the module setters.

## 26. Persisted Long-Running Tasks (doc §22)

`LongRunnable` (Serializable `TaskRunnable`) → `TaskExecutorManager.execute(task, creator, resource, resSubPath, scheduledDate)` → row in `o_ex_task` (XStream). Status `newTask` → `inWork` (`PersistentTaskDAO.pickTaskForRun()`, row lock, node ID + boot ID) → `done` / `failed`. Started by `ExecutorJob` every 5 min on every node, or at once with `isDelayed() == false`. Restart recovery: `inWork` rows of the same node with an old boot ID run again, so `run()` must be idempotent. Store keys only; get services via `CoreSpringFactory.getImpl()` in `run()`. Events `TaskEvent` on `TaskExecutorManager.TASK_EVENTS`. Full pool → task stays `newTask`.

## 27. Clustering (doc §28)

Config: `cluster.mode` (`SingleVM`/`Cluster`), `node.id`, `cluster.singleton.services`, `jms.broker.url` (embedded Artemis by default). Services via `Coordinator`: `ClusterEventBus` (JMS topic `olat/{instance.id}/sysbus`; every event, also local ones, goes through the broker and is delivered asynchronously on every node; `MultiUserEvent.isEventOnThisNode()`), `ClusterLocker` (`oc_lock`, released on logout), `ClusterSyncer` (`doInSync()`, row lock in `o_plock`), `InfinispanCacher` (local caches only, no replication; L2 cache local too). Per node: caches, REST rate-limit counters, AI pools, session mappers. **New in 21.2.0:** per node also WebSocket channels (node of the HTTP session), MCP identity cache and rate limits.

## 28. Security Architecture (doc §34)

Map: filters (`SameSiteCookieFilter`, `HeadersFilter`, `RestApiLoginFilter`, **New in 21.2.0:** `McpAuthFilter`, WebSocket `Origin` check) → dispatch (CSRF token, URL timestamps, roles) → render (`$r.escapeHtml()`, sanitizer) → content domain for scripted content → outbound `HttpClientService` + `ProtectionProfile`. CSP = `CSPModule` + all `CSPDirectiveProvider` beans. Secrets: `AesGcmCipher`, `setSecretStringProperty()`. Audit: `Tracing.M_AUDIT`, `o_loggingtable`, `o_api_audit_log` (channels `rest`, `mcp`), `o_ai_usage_log`.

## 29. Metrics & Configuration Report (doc §39)

**New in 21.2.0:** `/metrics` (Prometheus/OpenMetrics, Micrometer) and `/metrics/config`, off by default (`metrics.enabled`), allowlist + 404 for proxied requests. Add a metric with a `MeterBinder` bean in the feature package (`manager`): live `MeterBinder`, `RefreshableMeterBinder`, or `AbstractCachedMetrics` for queries and remote calls (own `getGroup()` per binder, `getMaxAge()`, `refresh(query, refresher, onError)`, query timeout `AbstractCachedMetrics.QUERY_TIMEOUT_HINT`). Names `openolat_*` with base units; label values only from the code, never IDs or free text. Config report: `ConfigOnOff` (L1), `@ConfigExport` on `@Value` fields (L2), `ConfigFactProvider` (L3); `SecretPropertyKeys` keeps secrets out. Job metrics use the job details bean name as `job_name`: never leave a `JobDetailFactoryBean` without `id`/`name`. Details: `org/olat/core/commons/services/metrics/package.md`.

## 30. Accessibility (doc §15)

Framework renderers write the ARIA attributes. Icon-only link: `link.setAriaLabel(...)`; hidden context text: `$r.screenreaderOnly("text")`; `setMandatory(true)` also sets `aria-required`.

**Callouts:** trigger `link.setAriaDialogOpener()`; `CloseableCalloutWindowController` sets `aria-expanded` and returns the focus to the trigger. **Changed in 21.1.0:** pass the trigger `Link`/`FormLink` (not a DOM id); the aria label falls back to the trigger title; the focus goes to the first visible element.

**Changed in 21.2.0, focus after a server response (OO-9603):** `functions.js` puts the focus back on the same element, or on its closest replacement, when a response redraws it (client part: `doc/openolat-frontend.md` §36.1).
- Keep component objects when a controller rebuilds a part of the page: a new component gets a new DOM id (e.g. `RepositoryEntryRuntimeController.initToolbar()` refills its dropdowns with `removeAllComponents()`)
- A focusable element that a renderer writes needs an id that stays the same across redraws
- Do not send a focus command (`FormJSHelper.getFormFocusCommand()`) to restore the focus; `FormItem.setFocus()` / `Link.setFocus()` only to move it to a new place
- Validation errors: `FormBasicController` moves the focus to the first error field on `EVNT_VALIDATION_NOK` and after a validating `FormLink`; an override of `validateFormLogic()` calls `super.validateFormLogic(ureq)`
- Modals: the framework returns the focus to the opener and focuses the first field; no `setFocus(true)` on the first field of a modal form, no `pushDialogFocus`/`popDialogFocus` from a modal controller
- No focus opt-in classes or `onfocus` hooks (`o_info.lastFormFocusEl`, `o_can_have_focus` are removed)

**New in 21.3.0, announcements (OO-10252, WCAG 4.1.3):** one common live region (`#o_live_regions`, inside an open modal the regions of the topmost dialog) for results and status changes that do not move the focus.
- `getWindowControl().announce(text)` (polite) or `announceError(text)` (assertive, errors only); in a form item `getRootForm().getWindowControl()`. Plain text: remove HTML with `FilterFactory.getHtmlTagAndDescapingFilter()`
- Short text, important word first ("12 Einträge"); not what the focused element already says (checked, expanded, pressed); nothing on page load
- Never an own `aria-live`, `role="status"` or `role="alert"` region for a text that changes
- Renderer path (text exists only at render time, a component has no `WindowControl`): `<script>o_announce('...')</script>` with `StringHelper.escapeJavaScript()`, as in `AbstractFlexiTableRenderer`, `DayNavRenderer`, `CountDownComponentRenderer`
- Announced by the framework, do not repeat: FlexiTable (§6), info box (`showInfo()`), chosen file and upload errors, autocompletion results, tag selection, repeatable field group, day navigation, countdown, chat, assessment mode
- Client part (queue, delays, dialog regions): `doc/openolat-frontend.md` §36.3

## 31. Key Conventions

- Always use `listenTo()` for child controllers
- Always `removeAsListenerAndDispose()` before replacing controllers
- Always escape user text in templates with `$r.escapeHtml()`
- Always use JPQL parameters for queries
- Never access `bcroot/` directly — use VFS
- Never do business logic during rendering
- Module classes extend `AbstractSpringModule` for feature toggles
- Test CSS selectors prefixed with `o_sel_`
- Use `Tracing.createLoggerFor()` for logging (returns a Log4j2 `Logger`), never instantiate loggers directly
- Use parameterized log messages: `log.info("msg: {}", val)`
- Choose the `ProtectionProfile` by the origin of the URL; when in doubt `USER_PROVIDED`
- Announce results and status changes with `getWindowControl().announce()`, never with an own live region (§30)
