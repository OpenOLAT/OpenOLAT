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
package org.olat.admin.sysinfo.manager;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class SessionStatsManagerTest extends OlatTestCase {
	
	@Autowired
	private SessionStatsManager sessionStatsManager;
	
	@Test
	public void shouldCountTotals() {
		long clicks = sessionStatsManager.getAuthenticatedClicksTotal();
		long polls = sessionStatsManager.getAuthenticatedPollsTotal();
		long requests = sessionStatsManager.getRequestsTotal();
		long restRequests = sessionStatsManager.getRestRequestsTotal();
		
		sessionStatsManager.incrementAuthenticatedClick();
		sessionStatsManager.incrementAuthenticatedPollerClick();
		sessionStatsManager.incrementRequest();
		sessionStatsManager.incrementRestRequest();
		
		assertThat(sessionStatsManager.getAuthenticatedClicksTotal()).isEqualTo(clicks + 1);
		assertThat(sessionStatsManager.getAuthenticatedPollsTotal()).isEqualTo(polls + 1);
		assertThat(sessionStatsManager.getRequestsTotal()).isEqualTo(requests + 1);
		assertThat(sessionStatsManager.getRestRequestsTotal()).isEqualTo(restRequests + 1);
	}
	
	@Test
	public void shouldNotResetTotalsWithSample() {
		sessionStatsManager.incrementRequest();
		long requests = sessionStatsManager.getRequestsTotal();
		
		sessionStatsManager.takeSample();
		
		assertThat(sessionStatsManager.getRequestsTotal()).isEqualTo(requests);
	}
}
