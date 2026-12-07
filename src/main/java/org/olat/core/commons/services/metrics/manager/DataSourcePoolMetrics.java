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

import java.util.concurrent.atomic.AtomicLong;

import org.olat.admin.sysinfo.manager.DatabaseStatsManager;
import org.olat.admin.sysinfo.model.DatabaseConnectionVO;
import org.olat.core.commons.services.metrics.RefreshableMeterBinder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Component
public class DataSourcePoolMetrics implements RefreshableMeterBinder {
	
	private final AtomicLong active = new AtomicLong();
	private final AtomicLong idle = new AtomicLong();
	private final AtomicLong max = new AtomicLong(-1);
	
	@Autowired
	private DatabaseStatsManager databaseStatsManager;
	
	@Override
	public void bindTo(MeterRegistry registry) {
		Gauge.builder("jdbc.connections.active", this, metrics -> metrics.getValue(active))
				.description("Connections of the pool in use")
				.register(registry);
		Gauge.builder("jdbc.connections.idle", this, metrics -> metrics.getValue(idle))
				.description("Open connections of the pool not in use")
				.register(registry);
		Gauge.builder("jdbc.connections.max", this, metrics -> metrics.getValue(max))
				.description("Maximum size of the pool")
				.register(registry);
	}
	
	private double getValue(AtomicLong value) {
		return max.get() < 0 ? Double.NaN : value.get();
	}
	
	@Override
	public void refresh() {
		DatabaseConnectionVO connections = databaseStatsManager.getConnectionInfos();
		active.set(connections.getActiveConnectionCount());
		idle.set(connections.getCurrentConnectionCount() - connections.getActiveConnectionCount());
		max.set(databaseStatsManager.getMaxConnections());
	}
}
