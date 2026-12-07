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
package org.olat.core.commons.services.metrics.manager;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.metrics.CachedMeterBinder;
import org.olat.core.commons.services.metrics.RefreshableMeterBinder;
import org.olat.core.logging.Tracing;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.core.instrument.binder.jvm.ClassLoaderMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmGcMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmInfoMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmThreadMetrics;
import io.micrometer.core.instrument.binder.system.FileDescriptorMetrics;
import io.micrometer.core.instrument.binder.system.ProcessorMetrics;
import io.micrometer.core.instrument.binder.system.UptimeMetrics;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import jakarta.annotation.PreDestroy;

/**
 * Holds the Prometheus registry of the node. Only one scrape at a time refreshes
 * the values of the refreshable binders, a concurrent scrape writes the last values.
 * The cached binders are refreshed asynchronously, on one own thread per maximum age,
 * so a slow refresh never delays a scrape or the binders of a shorter maximum age.
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Service
public class MetricsRegistry implements SmartInitializingSingleton {
	
	private static final Logger log = Tracing.createLoggerFor(MetricsRegistry.class);
	private static final Duration RETRY_AFTER_FAILURE = Duration.ofMinutes(1);
	private static final long SHUTDOWN_WAIT_SECONDS = 5;
	
	private final PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
	private final ReentrantLock refreshLock = new ReentrantLock();
	private final List<AutoCloseable> closeables = new ArrayList<>();
	private final Map<Duration, ExecutorService> executors = new HashMap<>();
	private List<RefreshableMeterBinder> refreshableBinders = List.of();
	private List<CachedRefresh> cachedRefreshes = List.of();
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private List<MeterBinder> meterBinders;
	
	@Override
	public void afterSingletonsInstantiated() {
		JvmGcMetrics gcMetrics = new JvmGcMetrics();
		closeables.add(gcMetrics);
		
		List<MeterBinder> binders = new ArrayList<>();
		binders.add(new ClassLoaderMetrics());
		binders.add(new JvmMemoryMetrics());
		binders.add(gcMetrics);
		binders.add(new JvmThreadMetrics());
		binders.add(new JvmInfoMetrics());
		binders.add(new ProcessorMetrics());
		binders.add(new UptimeMetrics());
		binders.add(new FileDescriptorMetrics());
		binders.addAll(meterBinders);
		bind(binders);
	}
	
	void bind(List<MeterBinder> binders) {
		binders.forEach(binder -> binder.bindTo(registry));
		refreshableBinders = binders.stream()
				.filter(RefreshableMeterBinder.class::isInstance)
				.map(RefreshableMeterBinder.class::cast)
				.toList();
		cachedRefreshes = binders.stream()
				.filter(CachedMeterBinder.class::isInstance)
				.map(binder -> createCachedRefresh((CachedMeterBinder)binder))
				.toList();
		for (CachedRefresh cachedRefresh : cachedRefreshes) {
			Gauge.builder("openolat.metrics.refresh.timestamp", cachedRefresh, CachedRefresh::getLastSuccessSeconds)
					.description("Time of the last successful refresh of a cached group of values")
					.tag("group", cachedRefresh.binder.getGroup())
					.baseUnit("seconds")
					.register(registry);
		}
	}
	
	private CachedRefresh createCachedRefresh(CachedMeterBinder binder) {
		Duration maxAge = binder.getMaxAge();
		ExecutorService executor = executors.computeIfAbsent(maxAge, MetricsRegistry::createExecutor);
		return new CachedRefresh(binder, maxAge, executor);
	}
	
	private static ExecutorService createExecutor(Duration maxAge) {
		String threadName = "metrics-refresh-" + maxAge.toSeconds() + "s";
		return Executors.newSingleThreadExecutor(runnable -> {
			Thread thread = new Thread(runnable, threadName);
			thread.setDaemon(true);
			return thread;
		});
	}
	
	public void scrape(OutputStream out, String contentType) throws IOException {
		cachedRefreshes.forEach(this::startRefreshIfOutdated);
		if (refreshLock.tryLock()) {
			try {
				refreshableBinders.forEach(this::refresh);
			} finally {
				refreshLock.unlock();
			}
		}
		registry.scrape(out, contentType);
	}
	
	private void refresh(RefreshableMeterBinder binder) {
		try {
			binder.refresh();
		} catch (Exception e) {
			log.warn("Refresh of the metrics of {} failed", binder.getClass().getSimpleName(), e);
		}
	}
	
	private void startRefreshIfOutdated(CachedRefresh cachedRefresh) {
		if (cachedRefresh.isOutdated() && cachedRefresh.inProgress.compareAndSet(false, true)) {
			try {
				cachedRefresh.executor.execute(() -> refreshCache(cachedRefresh));
			} catch (RejectedExecutionException e) {
				cachedRefresh.inProgress.set(false);
			}
		}
	}
	
	private void refreshCache(CachedRefresh cachedRefresh) {
		cachedRefresh.lastAttempt = System.currentTimeMillis();
		try {
			cachedRefresh.binder.refreshCache();
			dbInstance.commitAndCloseSession();
			cachedRefresh.lastSuccess = System.currentTimeMillis();
			cachedRefresh.lastFailed = false;
		} catch (Exception e) {
			cachedRefresh.lastFailed = true;
			dbInstance.rollbackAndCloseSession();
			log.warn("Refresh of the metrics of {} failed", cachedRefresh.binder.getClass().getSimpleName(), e);
		} finally {
			cachedRefresh.inProgress.set(false);
		}
	}
	
	boolean isRefreshInProgress() {
		return cachedRefreshes.stream().anyMatch(cachedRefresh -> cachedRefresh.inProgress.get());
	}
	
	@PreDestroy
	public void close() {
		executors.values().forEach(ExecutorService::shutdownNow);
		for (ExecutorService executor : executors.values()) {
			try {
				executor.awaitTermination(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
		for (AutoCloseable closeable : closeables) {
			try {
				closeable.close();
			} catch (Exception e) {
				log.warn("", e);
			}
		}
		registry.close();
	}
	
	private static class CachedRefresh {
		
		private final CachedMeterBinder binder;
		private final Duration maxAge;
		private final ExecutorService executor;
		private final AtomicBoolean inProgress = new AtomicBoolean();
		private volatile long lastAttempt;
		private volatile long lastSuccess;
		private volatile boolean lastFailed;
		
		private CachedRefresh(CachedMeterBinder binder, Duration maxAge, ExecutorService executor) {
			this.binder = binder;
			this.maxAge = maxAge;
			this.executor = executor;
		}
		
		private boolean isOutdated() {
			Duration wait = lastFailed && RETRY_AFTER_FAILURE.compareTo(maxAge) < 0 ? RETRY_AFTER_FAILURE : maxAge;
			return System.currentTimeMillis() - lastAttempt >= wait.toMillis();
		}
		
		private double getLastSuccessSeconds() {
			return lastSuccess == 0 ? Double.NaN : lastSuccess / 1000d;
		}
	}
}
