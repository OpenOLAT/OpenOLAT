# Metrics

**Package:** `org.olat.core.commons.services.metrics` · **New in 21.2.0** (OO-10141)

OpenOlat gives its metrics in the Prometheus and OpenMetrics format at `/metrics`, and a configuration report at `/metrics/config`. A scraper such as Grafana Alloy calls both resources directly on the Tomcat port of each node. The library is Micrometer with the Prometheus registry.

## Resources and access

| Resource | Content | Format |
|---|---|---|
| `GET /metrics` | All meters of the node | Prometheus text 0.0.4, OpenMetrics 1.0 if the `Accept` header asks for it |
| `GET /metrics/config` | Configuration report of the instance | JSON, OpenMetrics if the `Accept` header asks for a metrics format |

`MetricsDispatcher` serves both resources. It creates no session. It checks these rules in this order, and the first rule that fails gives the same 404 as an unknown path:

1. `metrics.enabled` is `true` (default `false`). For `/metrics/config`, `metrics.config.enabled` is `true` too.
2. The request has no `Forwarded`, `X-Real-IP` or `X-Forwarded-*` header. A request through the reverse proxy always has one.
3. The client address is in `metrics.allowed.ips` (default `127.0.0.1,::1`). `IPRange` compares parsed IPv4 and IPv6 addresses and CIDR ranges.
4. If `metrics.token` has a value, the request has `Authorization: Bearer <token>`.

`MetricsModule` reads the 4 properties at startup and builds the immutable `MetricsAccessPolicy`. A change needs a restart. There is no administration page.

## Classes

| Class | Role |
|---|---|
| `MetricsModule` | The 4 properties, `getAccessPolicy()` |
| `MetricsAccessPolicy` | Rules 2 to 4 above |
| `AbstractCachedMetrics` | Base class for binders with database queries or remote calls. Holds the query timeout `QUERY_TIMEOUT_HINT`, `QUERY_TIMEOUT_MILLIS` (5 s). |
| `CachedMeterBinder`, `RefreshableMeterBinder` | Interfaces for the 2 kinds of binders that need a refresh |
| `manager.MetricsRegistry` | The `PrometheusMeterRegistry`. Collects all `MeterBinder` beans at startup, refreshes them and writes the scrape. |
| `manager.MetricsDispatcher` | `/metrics` and `/metrics/config`, content negotiation |
| `manager.CoreMetrics`, `SessionMetrics`, `DataSourcePoolMetrics`, `SchedulerJobMetricsListener` | Build info, module on/off, sessions, requests, indexer, connection pool, background jobs |
| `manager.UsageMetrics`, `manager.UsageMetricsDAO` | The database counts across modules (users, learning resources, courses, certificates, badges and more) |
| `model.KeyCount`, `model.StatusCount`, `model.TypeStatusCount`, `model.RevisionsStatistics` | Result records of the `UsageMetricsDAO` queries |
| `manager.ConfigReportMetricsWriter` | OpenMetrics output of the configuration report |

Binders of a feature live in the package of the feature, sub-package `manager`, for example `org.olat.modules.bigbluebutton.manager.BigBlueButtonMetrics` and `org.olat.core.commons.services.doceditor.onlyoffice.manager.OnlyOfficeMetrics`. Other packages use only the root package of this service, never `manager`.

## Add a metric

A feature adds a Spring bean that implements `MeterBinder`. `MetricsRegistry` finds it at startup. Choose the kind by the cost of the value:

| Kind | Interface or class | When the value is read | Use for |
|---|---|---|---|
| Live | `MeterBinder` | At each scrape, by the gauge function | A field or counter in memory |
| Refreshable | `RefreshableMeterBinder` | `refresh()` before each scrape; a concurrent scrape does not wait | Cheap values that need a step before the read |
| Cached | `AbstractCachedMetrics` | In the background, when the value is older than `getMaxAge()`. The scrape answers from memory. | Database queries, calls to a remote system |

A cached binder:

```java
@Component
public class MyFeatureMetrics extends AbstractCachedMetrics {
	
	private volatile double items = Double.NaN;
	
	@Autowired
	private MyFeatureDAO myFeatureDao;
	
	@Override
	public String getGroup() {
		return "myfeature";
	}
	
	@Override
	public Duration getMaxAge() {
		return Duration.ofMinutes(5);
	}
	
	@Override
	protected void bindMeters(MeterRegistry registry) {
		Gauge.builder("openolat.myfeature.items", this, metrics -> metrics.items)
				.description(cached("Items of my feature"))
				.register(registry);
	}
	
	@Override
	public void refreshCache() {
		refresh("myfeature_items", () -> items = myFeatureDao.countItems(), () -> items = Double.NaN);
	}
}
```

- `refresh(query, refresher, onError)` runs one query in its own try/catch, measures it in `openolat_metrics_query_seconds{query,result}` and logs only a timeout or a change between slow and fast. A failing query does not stop the others.
- The error action sets a simple value to `NaN`. For a `MultiGauge` use `clear(multiGauge)`, and register the rows with `register(multiGauge, rows)`: the `MultiGauge` holds its rows only weakly.
- `cached(description)` adds "cached, refreshed at most every N min" to the HELP text.
- Set the timeout on each query: `.setHint(AbstractCachedMetrics.QUERY_TIMEOUT_HINT, AbstractCachedMetrics.QUERY_TIMEOUT_MILLIS)`.
- Each binder uses its own group. The group is the label of `openolat_metrics_refresh_timestamp_seconds{group}`, the time stamp that the alert for a hanging refresh uses. For a second binder with the same group, Micrometer keeps only the first time stamp. Binders with the same maximum age share one refresh thread.

## Rules for names and labels

- Prefix `openolat_` in the Prometheus name (`openolat.` in Micrometer). Only this prefix has unlimited retention.
- Base units with the unit as suffix (`seconds`, `bytes`). Counters end with `_total`.
- A label value comes from the code: a fixed set of values, for example an enum or the type of a course element. Never an ID, a name, a URL or other free text. Each new label value is a new time series for ever.
- No labels `instance`, `job`, `type`, `location` or `environment` for the node: the scraper sets them. Use `job_name` for a background job.
- Cluster: a database count is the same on each node and is aggregated with `max()`. A value of the node (sessions, requests, jobs, memory) is aggregated with `sum()`.

## Configuration report

`org.olat.core.configuration.manager.ConfigReportService` builds the report in 3 levels. All levels are opt-in, so no level exports a value that a developer did not select.

| Level | Source | Content |
|---|---|---|
| 1 | Each `AbstractSpringModule` with `ConfigOnOff` | Module ID and on/off state |
| 2 | `@ConfigExport` on a `@Value` field of a module | Key, type, current value, shipped default from `olat.properties`, `changed` flag |
| 3 | A bean that implements `ConfigFactProvider` | Facts of one topic, `ConfigFact.of(name, value)` with a boolean, number or text value |

- The module ID is the bean name in lower case without the suffix `module`: `bigBlueButtonModule` becomes `bigbluebutton`.
- `SecretPropertyKeys.isSecret(key)` decides if a key or a field name is a secret. The report skips a `String` field that matches. `ConfigExportSecretTest` fails for such a field.
- A fact name contains only `[a-z0-9._-]` and comes from the code, never from data that an administrator enters.

## Tests

`MetricsAccessPolicyTest`, `MetricsDispatcherTest`, `MetricsDispatcherFormatTest`, `MetricsRegistryTest`, `CoreMetricsTest`, `SessionMetricsTest`, `DataSourcePoolMetricsTest`, `SchedulerJobMetricsListenerTest`, `UsageMetricsTest`, `UsageMetricsDAOTest`, `ConfigReportMetricsWriterTest`; in `org.olat.core.configuration.manager`: `ConfigReportServiceTest`, `ConfigValuesTest`, `ConfigExportSecretTest`, `ConfigFactsTest`.
