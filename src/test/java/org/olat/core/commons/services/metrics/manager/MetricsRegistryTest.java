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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.metrics.CachedMeterBinder;
import org.olat.core.commons.services.metrics.RefreshableMeterBinder;
import org.springframework.test.util.ReflectionTestUtils;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.prometheus.metrics.expositionformats.PrometheusTextFormatWriter;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class MetricsRegistryTest {
	
	private MetricsRegistry metricsRegistry;
	
	@Before
	public void createRegistry() {
		metricsRegistry = new MetricsRegistry();
		ReflectionTestUtils.setField(metricsRegistry, "dbInstance", mock(DB.class));
	}
	
	@After
	public void closeRegistry() {
		metricsRegistry.close();
	}
	
	@Test
	public void shouldNotWaitForRunningRefresh() throws Exception {
		BlockingBinder binder = new BlockingBinder();
		metricsRegistry.bind(List.of(binder));
		
		CompletableFuture<String> firstScrape = CompletableFuture.supplyAsync(this::scrape);
		assertThat(binder.refreshStarted.await(10, TimeUnit.SECONDS)).isTrue();
		
		String secondScrape = scrape();
		
		assertThat(binder.refreshCount.get()).isEqualTo(1);
		assertThat(secondScrape).contains("test_value 0.0");
		
		binder.releaseRefresh.countDown();
		assertThat(firstScrape.get(10, TimeUnit.SECONDS)).contains("test_value 42.0");
	}
	
	@Test
	public void shouldNotWaitForCachedRefresh() throws Exception {
		BlockingCachedBinder binder = new BlockingCachedBinder(Duration.ofHours(1));
		metricsRegistry.bind(List.of(binder));
		
		String firstScrape = scrape();
		assertThat(binder.refreshStarted.await(10, TimeUnit.SECONDS)).isTrue();
		String secondScrape = scrape();
		
		assertThat(firstScrape).contains("cached_value 0.0").contains("openolat_metrics_refresh_timestamp_seconds{group=\"test\"} NaN");
		assertThat(secondScrape).contains("cached_value 0.0");
		assertThat(binder.refreshCount.get()).isEqualTo(1);
		
		binder.releaseRefresh.countDown();
		waitForRefreshes();
		String thirdScrape = scrape();
		
		assertThat(thirdScrape).contains("cached_value 42.0").doesNotContain("group=\"test\"} NaN");
		assertThat(binder.refreshCount.get()).isEqualTo(1);
	}
	
	@Test
	public void shouldRefreshAgainAfterMaxAge() throws Exception {
		BlockingCachedBinder binder = new BlockingCachedBinder(Duration.ZERO);
		binder.releaseRefresh.countDown();
		metricsRegistry.bind(List.of(binder));
		
		scrape();
		waitForRefreshes();
		scrape();
		waitForRefreshes();
		
		assertThat(binder.refreshCount.get()).isEqualTo(2);
	}
	
	@Test
	public void shouldRefreshAgainAfterException() throws Exception {
		BlockingCachedBinder binder = new BlockingCachedBinder(Duration.ZERO);
		binder.failFirstRefresh = true;
		binder.releaseRefresh.countDown();
		binder.releaseLaterRefresh = new CountDownLatch(1);
		metricsRegistry.bind(List.of(binder));
		
		scrape();
		waitForRefreshes();
		assertThat(scrape()).contains("group=\"test\"} NaN");
		binder.releaseLaterRefresh.countDown();
		waitForRefreshes();
		
		assertThat(binder.refreshCount.get()).isEqualTo(2);
		assertThat(scrape()).contains("cached_value 42.0");
	}
	
	private void waitForRefreshes() throws InterruptedException {
		for (int i = 0; i < 100 && metricsRegistry.isRefreshInProgress(); i++) {
			Thread.sleep(50);
		}
		assertThat(metricsRegistry.isRefreshInProgress()).isFalse();
	}
	
	private String scrape() {
		try {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			metricsRegistry.scrape(out, PrometheusTextFormatWriter.CONTENT_TYPE);
			return out.toString(StandardCharsets.UTF_8);
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}
	
	private static class BlockingBinder implements RefreshableMeterBinder {
		
		private final AtomicLong value = new AtomicLong();
		private final AtomicInteger refreshCount = new AtomicInteger();
		private final CountDownLatch refreshStarted = new CountDownLatch(1);
		private final CountDownLatch releaseRefresh = new CountDownLatch(1);
		
		@Override
		public void bindTo(MeterRegistry registry) {
			Gauge.builder("test.value", value, AtomicLong::get).register(registry);
		}
		
		@Override
		public void refresh() {
			refreshCount.incrementAndGet();
			refreshStarted.countDown();
			try {
				releaseRefresh.await(10, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			value.set(42);
		}
	}
	
	private static class BlockingCachedBinder implements CachedMeterBinder {
		
		private final Duration maxAge;
		private final AtomicLong value = new AtomicLong();
		private final AtomicInteger refreshCount = new AtomicInteger();
		private final CountDownLatch refreshStarted = new CountDownLatch(1);
		private final CountDownLatch releaseRefresh = new CountDownLatch(1);
		private volatile CountDownLatch releaseLaterRefresh = new CountDownLatch(0);
		private boolean failFirstRefresh;
		
		private BlockingCachedBinder(Duration maxAge) {
			this.maxAge = maxAge;
		}
		
		@Override
		public void bindTo(MeterRegistry registry) {
			Gauge.builder("cached.value", value, AtomicLong::get).register(registry);
		}
		
		@Override
		public String getGroup() {
			return "test";
		}
		
		@Override
		public Duration getMaxAge() {
			return maxAge;
		}
		
		@Override
		public void refreshCache() {
			int count = refreshCount.incrementAndGet();
			refreshStarted.countDown();
			try {
				releaseRefresh.await(10, TimeUnit.SECONDS);
				if (count > 1) {
					releaseLaterRefresh.await(10, TimeUnit.SECONDS);
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			if (failFirstRefresh && count == 1) {
				throw new IllegalStateException("Test");
			}
			value.set(42);
		}
	}
}
