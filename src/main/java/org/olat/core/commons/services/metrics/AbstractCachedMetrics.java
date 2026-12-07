/**
 * <a href="https://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); <br>
 * you may not use this file except in compliance with the License.<br>
 * You may obtain a copy of the License at the
 * <a href="https://www.apache.org/licenses/LICENSE-2.0">Apache homepage</a>
 * <p>
 * Unless required by applicable law or agreed to in writing,<br>
 * software distributed under the License is distributed on an "AS IS" BASIS, <br>
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. <br>
 * See the License for the specific language governing permissions and <br>
 * limitations under the License.
 * <p>
 * Initial code contributed and copyrighted by<br>
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.core.commons.services.metrics;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.persistence.DB;
import org.olat.core.logging.Tracing;
import org.springframework.beans.factory.annotation.Autowired;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.MultiGauge.Row;
import io.micrometer.core.instrument.Timer;

/**
 * Runs each query of a cached binder in its own try/catch and measures it.
 * A failing query calls its error action, which sets its values to NaN or removes
 * its rows, and does not stop the other queries. A log line is written on a failure and when
 * a query becomes slow or fast again, not at every refresh.
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public abstract class AbstractCachedMetrics implements CachedMeterBinder {
	
	private static final Logger log = Tracing.createLoggerFor(AbstractCachedMetrics.class);
	
	public static final String QUERY_TIMEOUT_HINT = "jakarta.persistence.query.timeout";
	public static final int QUERY_TIMEOUT_MILLIS = 5000;
	static final long SLOW_QUERY_MILLIS = 1000;
	
	private final Set<String> slowQueries = ConcurrentHashMap.newKeySet();
	private final Map<MultiGauge, List<? extends Row<?>>> currentRows = new ConcurrentHashMap<>();
	private MeterRegistry registry;
	
	@Autowired
	private DB dbInstance;
	
	@Override
	public final void bindTo(MeterRegistry meterRegistry) {
		registry = meterRegistry;
		bindMeters(meterRegistry);
	}
	
	protected abstract void bindMeters(MeterRegistry meterRegistry);
	
	protected String cached(String description) {
		return description + ", cached, refreshed at most every " + getMaxAge().toMinutes() + " min";
	}
	
	protected void refresh(String query, Runnable refresher, Runnable onError) {
		long start = System.nanoTime();
		String result = "success";
		try {
			refresher.run();
		} catch (Exception e) {
			result = "failure";
			log.warn("Metrics query {} failed", query, e);
			dbInstance.rollbackAndCloseSession();
			onError.run();
		} finally {
			long durationNanos = System.nanoTime() - start;
			Timer.builder("openolat.metrics.query")
					.description("Duration of the metrics queries")
					.tag("query", query)
					.tag("result", result)
					.register(registry)
					.record(durationNanos, TimeUnit.NANOSECONDS);
			logSlowChange(query, TimeUnit.NANOSECONDS.toMillis(durationNanos));
		}
	}
	
	/**
	 * MultiGauge holds the values of its rows only weakly, the current rows are kept here.
	 */
	protected void register(MultiGauge multiGauge, List<? extends Row<?>> rows) {
		currentRows.put(multiGauge, rows);
		multiGauge.register(rows, true);
	}
	
	protected Runnable clear(MultiGauge multiGauge) {
		return () -> register(multiGauge, List.of());
	}
	
	private void logSlowChange(String query, long durationMillis) {
		if (durationMillis > SLOW_QUERY_MILLIS) {
			if (slowQueries.add(query)) {
				log.warn("Metrics query {} is slow: {} ms", query, durationMillis);
			}
		} else if (slowQueries.remove(query)) {
			log.info("Metrics query {} is fast again: {} ms", query, durationMillis);
		}
	}
}
