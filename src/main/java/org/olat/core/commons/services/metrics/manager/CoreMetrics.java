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

import java.util.Map;
import java.util.Objects;
import java.util.function.ToLongFunction;

import org.olat.admin.sysinfo.manager.SessionStatsManager;
import org.olat.core.configuration.AbstractSpringModule;
import org.olat.core.configuration.ConfigOnOff;
import org.olat.core.configuration.manager.ConfigReportService;
import org.olat.core.helpers.Settings;
import org.olat.core.util.StringHelper;
import org.olat.core.util.WebappHelper;
import org.olat.search.service.SearchServiceFactory;
import org.olat.search.service.SearchServiceImpl;
import org.olat.search.service.indexer.FullIndexerStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Component
public class CoreMetrics implements MeterBinder {
	
	@Autowired
	private SessionStatsManager sessionStatsManager;
	@Lazy
	@Autowired
	private Map<String, AbstractSpringModule> modules;
	
	@Override
	public void bindTo(MeterRegistry registry) {
		bindRequests(registry);
		bindIndexer(registry);
		
		Gauge.builder("openolat.build.info", () -> 1)
				.description("Version and revision of OpenOlat")
				.tag("version", Objects.requireNonNullElse(Settings.getVersion(), ""))
				.tag("revision", getRevision())
				.register(registry);
				
		for (Map.Entry<String, AbstractSpringModule> entry : modules.entrySet()) {
			if (entry.getValue() instanceof ConfigOnOff module) {
				Gauge.builder("openolat.module.enabled", module, m -> m.isEnabled() ? 1 : 0)
						.description("1 if the module is enabled, else 0")
						.tag("module", ConfigReportService.toModuleId(entry.getKey()))
						.register(registry);
			}
		}
	}
	
	private void bindRequests(MeterRegistry registry) {
		FunctionCounter.builder("openolat.authenticated.clicks", sessionStatsManager, SessionStatsManager::getAuthenticatedClicksTotal)
				.description("Clicks of authenticated users since the start of the node")
				.register(registry);
		FunctionCounter.builder("openolat.authenticated.polls", sessionStatsManager, SessionStatsManager::getAuthenticatedPollsTotal)
				.description("Poll calls of authenticated users since the start of the node")
				.register(registry);
		FunctionCounter.builder("openolat.http.requests", sessionStatsManager, SessionStatsManager::getRequestsTotal)
				.description("Requests since the start of the node")
				.register(registry);
		FunctionCounter.builder("openolat.rest.requests", sessionStatsManager, SessionStatsManager::getRestRequestsTotal)
				.description("REST API requests since the start of the node")
				.register(registry);
		Gauge.builder("openolat.dispatch.threads", sessionStatsManager, SessionStatsManager::getConcurrentCounter)
				.description("Requests handled at the moment, the scrape included")
				.register(registry);
	}
	
	private void bindIndexer(MeterRegistry registry) {
		Gauge.builder("openolat.indexer.last.full.index.started.timestamp", () -> getIndexerTime(FullIndexerStatus::getFullIndexStartedAtTime))
				.description("Start of the last full index")
				.baseUnit("seconds")
				.register(registry);
		Gauge.builder("openolat.indexer.last.full.index.completed.timestamp", () -> getIndexerTime(FullIndexerStatus::getLastFullIndexTime))
				.description("End of the last full index")
				.baseUnit("seconds")
				.register(registry);
	}
	
	private static double getIndexerTime(ToLongFunction<FullIndexerStatus> time) {
		if (SearchServiceFactory.getService() instanceof SearchServiceImpl searchService) {
			FullIndexerStatus status = searchService.getFullIndexerStatus();
			if (status != null) {
				long millis = time.applyAsLong(status);
				if (millis > 1) {
					return millis / 1000d;
				}
			}
		}
		return Double.NaN;
	}
	
	private static String getRevision() {
		if (StringHelper.containsNonWhitespace(WebappHelper.getRevisionNumber())) {
			return WebappHelper.getRevisionNumber() + ":" + WebappHelper.getChangeSet();
		}
		return Objects.requireNonNullElse(Settings.getRepoRevision(), "");
	}
}
