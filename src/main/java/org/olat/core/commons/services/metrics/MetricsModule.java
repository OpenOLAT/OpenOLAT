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

import org.olat.core.configuration.AbstractSpringModule;
import org.olat.core.util.coordinate.CoordinatorManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The properties are only read from olat.properties and olat.local.properties.
 * There are no setters, an administrator of the instance must not open the endpoints.
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Service("metricsModule")
public class MetricsModule extends AbstractSpringModule {
	
	@Value("${metrics.enabled:false}")
	private boolean enabled;
	@Value("${metrics.config.enabled:true}")
	private boolean configEnabled;
	@Value("${metrics.allowed.ips:127.0.0.1,::1}")
	private String allowedIps;
	@Value("${metrics.token:}")
	private String token;
	
	private MetricsAccessPolicy accessPolicy;
	
	@Autowired
	public MetricsModule(CoordinatorManager coordinatorManager) {
		super(coordinatorManager);
	}
	
	@Override
	public void init() {
		accessPolicy = new MetricsAccessPolicy(enabled, configEnabled,
				MetricsAccessPolicy.parseAllowedRanges(allowedIps), token);
	}
	
	@Override
	protected void initFromChangedProperties() {
		//
	}
	
	public boolean isEnabled() {
		return enabled;
	}
	
	public boolean isConfigEnabled() {
		return configEnabled;
	}
	
	public MetricsAccessPolicy getAccessPolicy() {
		return accessPolicy;
	}
}
