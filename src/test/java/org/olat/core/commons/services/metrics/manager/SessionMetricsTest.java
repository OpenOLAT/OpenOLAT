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

import org.junit.Test;
import org.olat.admin.sysinfo.manager.SessionStatsManager;
import org.olat.admin.sysinfo.model.SessionCounts;
import org.olat.mcp.manager.McpIdentityCache;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class SessionMetricsTest extends OlatTestCase {
	
	@Autowired
	private SessionMetrics sessionMetrics;
	@Autowired
	private SessionStatsManager sessionStatsManager;
	@Autowired
	private McpIdentityCache mcpIdentityCache;
	
	@Test
	public void shouldReportAllSessionKinds() {
		SimpleMeterRegistry registry = new SimpleMeterRegistry();
		sessionMetrics.bindTo(registry);
		
		sessionMetrics.refresh();
		
		SessionCounts counts = sessionStatsManager.getSessionCounts();
		double sum = registry.find("openolat.sessions").gauges().stream().mapToDouble(Gauge::value).sum();
		assertThat(registry.find("openolat.sessions").gauges()).hasSize(6);
		assertThat(sum).isEqualTo(counts.authenticated() + counts.rest() + counts.webdav() + counts.content() + mcpIdentityCache.size());
		assertThat(registry.get("openolat.sessions").tag("kind", "user").gauge().value()).isEqualTo(counts.loggedInUsers());
	}
}
