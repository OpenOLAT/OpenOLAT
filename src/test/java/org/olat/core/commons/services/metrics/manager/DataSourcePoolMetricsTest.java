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

import org.junit.Test;
import org.olat.admin.sysinfo.manager.DatabaseStatsManager;
import org.olat.admin.sysinfo.model.DatabaseConnectionVO;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class DataSourcePoolMetricsTest extends OlatTestCase {
	
	@Autowired
	private DataSourcePoolMetrics dataSourcePoolMetrics;
	
	@Test
	public void shouldReportPoolOfTestDatabase() {
		SimpleMeterRegistry registry = new SimpleMeterRegistry();
		dataSourcePoolMetrics.bindTo(registry);
		
		dataSourcePoolMetrics.refresh();
		
		double active = registry.get("jdbc.connections.active").gauge().value();
		double idle = registry.get("jdbc.connections.idle").gauge().value();
		double max = registry.get("jdbc.connections.max").gauge().value();
		assertThat(active).isGreaterThanOrEqualTo(0);
		assertThat(idle).isGreaterThanOrEqualTo(0);
		assertThat(max).isGreaterThan(0).isGreaterThanOrEqualTo(active + idle);
	}
	
	@Test
	public void shouldReportNaNWithoutPool() {
		DatabaseStatsManager databaseStatsManager = mock(DatabaseStatsManager.class);
		when(databaseStatsManager.getConnectionInfos()).thenReturn(new DatabaseConnectionVO());
		when(databaseStatsManager.getMaxConnections()).thenReturn(-1L);
		DataSourcePoolMetrics metrics = new DataSourcePoolMetrics();
		ReflectionTestUtils.setField(metrics, "databaseStatsManager", databaseStatsManager);
		SimpleMeterRegistry registry = new SimpleMeterRegistry();
		metrics.bindTo(registry);
		
		metrics.refresh();
		
		assertThat(registry.get("jdbc.connections.active").gauge().value()).isNaN();
		assertThat(registry.get("jdbc.connections.idle").gauge().value()).isNaN();
		assertThat(registry.get("jdbc.connections.max").gauge().value()).isNaN();
	}
}
