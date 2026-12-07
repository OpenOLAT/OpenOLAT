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

import org.olat.admin.sysinfo.manager.SessionStatsManager;
import org.olat.admin.sysinfo.model.SessionCounts;
import org.olat.core.commons.services.metrics.RefreshableMeterBinder;
import org.olat.mcp.manager.McpIdentityCache;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The sessions of this node per kind. The kinds do not overlap,
 * a person with a web session and an MCP client counts in user and in mcp.
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Component
public class SessionMetrics implements RefreshableMeterBinder {
	
	private final AtomicLong users = new AtomicLong();
	private final AtomicLong guests = new AtomicLong();
	private final AtomicLong rest = new AtomicLong();
	private final AtomicLong webdav = new AtomicLong();
	private final AtomicLong content = new AtomicLong();
	private final AtomicLong mcp = new AtomicLong();
	
	@Autowired
	private SessionStatsManager sessionStatsManager;
	@Autowired
	private McpIdentityCache mcpIdentityCache;
	
	@Override
	public void bindTo(MeterRegistry registry) {
		register(registry, "user", users);
		register(registry, "guest", guests);
		register(registry, "rest", rest);
		register(registry, "webdav", webdav);
		register(registry, "content", content);
		register(registry, "mcp", mcp);
	}
	
	private void register(MeterRegistry registry, String kind, AtomicLong value) {
		Gauge.builder("openolat.sessions", value, AtomicLong::get)
				.description("Sessions of this node per kind")
				.tag("kind", kind)
				.register(registry);
	}
	
	@Override
	public void refresh() {
		SessionCounts counts = sessionStatsManager.getSessionCounts();
		users.set(counts.loggedInUsers());
		guests.set(counts.guests());
		rest.set(counts.rest());
		webdav.set(counts.webdav());
		content.set(counts.content());
		mcp.set(mcpIdentityCache.size());
	}
}
