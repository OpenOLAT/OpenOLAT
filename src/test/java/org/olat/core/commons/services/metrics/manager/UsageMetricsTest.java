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
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.junit.Test;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.doceditor.onlyoffice.manager.OnlyOfficeMetrics;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.prometheus.metrics.expositionformats.PrometheusTextFormatWriter;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class UsageMetricsTest extends OlatTestCase {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private UsageMetrics usageMetrics;
	@Autowired
	private OnlyOfficeMetrics onlyOfficeMetrics;
	@Autowired
	private UsageMetricsDAO usageMetricsDAO;
	@Autowired
	private MetricsRegistry metricsRegistry;
	
	@Test
	public void shouldScrapeUsageMetrics() throws Exception {
		usageMetrics.refreshCache();
		onlyOfficeMetrics.refreshCache();
		dbInstance.commitAndCloseSession();
		
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		metricsRegistry.scrape(out, PrometheusTextFormatWriter.CONTENT_TYPE);
		String scrape = out.toString(StandardCharsets.UTF_8);
		
		assertThat(scrape)
				.contains("openolat_users{status=\"active\"}")
				.contains("openolat_users{status=\"pending\"}")
				.contains("openolat_users{status=\"deleted\"}")
				.contains("openolat_repository_entries{")
				.contains("openolat_onlyoffice_open_documents{mode=\"read\"}")
				.contains("openolat_onlyoffice_open_documents{mode=\"write\"}")
				.contains("openolat_groups ")
				.contains("openolat_revisions_size_bytes ")
				.contains("openolat_metrics_refresh_timestamp_seconds{group=\"vfs\"}")
				.contains("openolat_metrics_refresh_timestamp_seconds{group=\"usage\"}")
				.contains("openolat_metrics_refresh_timestamp_seconds{group=\"onlyoffice\"}")
				.contains("openolat_metrics_query_seconds_count{query=\"users\",result=\"success\"}")
				.contains("openolat_authentications{provider=\"OLAT\"}")
				.contains("openolat_courses{design=\"learningpath\"}")
				.contains("openolat_courses{design=\"condition\"}")
				.contains("openolat_courses_with_lectures ")
				.contains("openolat_curriculum_products ")
				.contains("openolat_curriculum_implementations ")
				.contains("openolat_portfolio_binders ")
				.contains("openolat_media ")
				.contains("openolat_certificates{status=\"revoked\"}")
				.contains("openolat_certificates_current{validity=\"expired_renewable\"}")
				.contains("openolat_badges{status=\"reset\"}")
				.contains("openolat_badges_issued{validity=\"expired\"}")
				.contains("openolat_quality_generators ")
				.contains("openolat_quality_data_collections ")
				.contains("openolat_assessment_modes_seb ")
				.contains("openolat_projects ")
				.contains("openolat_organisations ")
				.contains("openolat_qpool_items ")
				.contains("openolat_lti_tools ")
				.contains("openolat_lti_platforms ");
	}
	
	@Test
	public void shouldContinueAfterFailingQuery() {
		UsageMetricsDAO failingDao = mock(UsageMetricsDAO.class);
		when(failingDao.countIdentitiesByStatus()).thenThrow(new IllegalStateException("Test"));
		when(failingDao.countBusinessGroups()).thenThrow(new IllegalStateException("Test"));
		when(failingDao.countRepositoryEntriesByTypeAndStatus()).thenAnswer(invocation -> usageMetricsDAO.countRepositoryEntriesByTypeAndStatus());
		
		UsageMetrics metrics = new UsageMetrics();
		ReflectionTestUtils.setField(metrics, "dbInstance", dbInstance);
		ReflectionTestUtils.setField(metrics, "usageMetricsDAO", failingDao);
		SimpleMeterRegistry registry = new SimpleMeterRegistry();
		metrics.bindTo(registry);
		
		metrics.refreshCache();
		
		assertThat(registry.find("openolat.users").gauges()).isEmpty();
		assertThat(registry.get("openolat.groups").gauge().value()).isNaN();
		assertThat(registry.get("openolat.groups").gauge().getId().getDescription()).isEqualTo("Groups, cached, refreshed at most every 5 min");
		assertThat(registry.find("openolat.repository.entries").gauges()).isNotEmpty();
		assertThat(registry.get("openolat.metrics.query").tags("query", "users", "result", "failure").timer().count()).isEqualTo(1);
		assertThat(registry.get("openolat.metrics.query").tags("query", "repository_entries", "result", "success").timer().count()).isEqualTo(1);
	}
	
	@Test
	public void shouldRemoveRowsOfFailingQuery() {
		UsageMetricsDAO dao = mock(UsageMetricsDAO.class);
		when(dao.countIdentitiesByStatus()).thenAnswer(invocation -> usageMetricsDAO.countIdentitiesByStatus())
				.thenThrow(new IllegalStateException("Test"));
		
		UsageMetrics metrics = new UsageMetrics();
		ReflectionTestUtils.setField(metrics, "dbInstance", dbInstance);
		ReflectionTestUtils.setField(metrics, "usageMetricsDAO", dao);
		SimpleMeterRegistry registry = new SimpleMeterRegistry();
		metrics.bindTo(registry);
		
		metrics.refreshCache();
		assertThat(registry.find("openolat.users").gauges()).isNotEmpty();
		
		metrics.refreshCache();
		assertThat(registry.find("openolat.users").gauges()).isEmpty();
		assertThat(registry.get("openolat.metrics.query").tags("query", "users", "result", "failure").timer().count()).isEqualTo(1);
	}
}
