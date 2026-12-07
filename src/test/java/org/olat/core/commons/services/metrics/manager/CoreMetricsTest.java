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

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.Test;
import org.olat.core.CoreSpringFactory;
import org.olat.core.configuration.AbstractSpringModule;
import org.olat.core.configuration.ConfigOnOff;
import org.olat.core.configuration.manager.ConfigReportService;
import org.olat.test.OlatTestCase;
import org.quartz.Scheduler;
import org.springframework.beans.factory.annotation.Autowired;

import io.prometheus.metrics.expositionformats.PrometheusTextFormatWriter;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class CoreMetricsTest extends OlatTestCase {
	
	@Autowired
	private MetricsRegistry metricsRegistry;
	@Autowired
	private Scheduler scheduler;
	
	@Test
	public void shouldBuildModuleIds() {
		assertThat(ConfigReportService.toModuleId("bigBlueButtonModule")).isEqualTo("bigbluebutton");
		assertThat(ConfigReportService.toModuleId("acModule")).isEqualTo("ac");
		assertThat(ConfigReportService.toModuleId("PFModule")).isEqualTo("pf");
		assertThat(ConfigReportService.toModuleId("LTI13Module")).isEqualTo("lti13");
		assertThat(ConfigReportService.toModuleId("youtubeProvider")).isEqualTo("youtubeprovider");
	}
	
	@Test
	public void shouldHaveUniqueModuleIds() {
		List<String> moduleIds = CoreSpringFactory.getBeansOfType(AbstractSpringModule.class).entrySet().stream()
				.filter(entry -> entry.getValue() instanceof ConfigOnOff)
				.map(entry -> ConfigReportService.toModuleId(entry.getKey()))
				.toList();
				
		assertThat(moduleIds).isNotEmpty().doesNotHaveDuplicates();
	}
	
	@Test
	public void shouldScrapeModuleEnabled() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		metricsRegistry.scrape(out, PrometheusTextFormatWriter.CONTENT_TYPE);
		String scrape = out.toString(StandardCharsets.UTF_8);
		
		assertThat(scrape)
				.contains("# TYPE openolat_module_enabled gauge")
				.contains("openolat_module_enabled{module=\"bigbluebutton\"}")
				.doesNotContain("module=\"metrics\"");
	}
	
	@Test
	public void shouldScrapeLiveMetrics() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		metricsRegistry.scrape(out, PrometheusTextFormatWriter.CONTENT_TYPE);
		String scrape = out.toString(StandardCharsets.UTF_8);
		
		assertThat(scrape)
				.contains("# TYPE openolat_authenticated_clicks_total counter")
				.contains("# TYPE openolat_authenticated_polls_total counter")
				.contains("# TYPE openolat_http_requests_total counter")
				.contains("# TYPE openolat_rest_requests_total counter")
				.contains("openolat_dispatch_threads ")
				.contains("openolat_indexer_last_full_index_started_timestamp_seconds ")
				.contains("openolat_indexer_last_full_index_completed_timestamp_seconds ")
				.contains("openolat_sessions{kind=\"user\"}")
				.contains("openolat_sessions{kind=\"mcp\"}");
	}
	
	@Test
	public void shouldRegisterJobListener() throws Exception {
		assertThat(scheduler.getListenerManager().getJobListener("openolat-metrics"))
				.isInstanceOf(SchedulerJobMetricsListener.class);
	}
}
