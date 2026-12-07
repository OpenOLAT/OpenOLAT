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
package org.olat.modules.bigbluebutton.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.Before;
import org.junit.Test;
import org.olat.core.commons.persistence.DB;
import org.olat.modules.bigbluebutton.BigBlueButtonManager;
import org.olat.modules.bigbluebutton.BigBlueButtonModule;
import org.olat.modules.bigbluebutton.model.BigBlueButtonRunningStatistics;
import org.springframework.test.util.ReflectionTestUtils;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class BigBlueButtonMetricsTest {
	
	private BigBlueButtonModule bigBlueButtonModule;
	private BigBlueButtonManager bigBlueButtonManager;
	private BigBlueButtonMeetingDAO bigBlueButtonMeetingDao;
	private SimpleMeterRegistry registry;
	private BigBlueButtonMetrics sut;
	
	@Before
	public void createMetrics() {
		bigBlueButtonModule = mock(BigBlueButtonModule.class);
		bigBlueButtonManager = mock(BigBlueButtonManager.class);
		bigBlueButtonMeetingDao = mock(BigBlueButtonMeetingDAO.class);
		sut = new BigBlueButtonMetrics();
		ReflectionTestUtils.setField(sut, "dbInstance", mock(DB.class));
		ReflectionTestUtils.setField(sut, "bigBlueButtonModule", bigBlueButtonModule);
		ReflectionTestUtils.setField(sut, "bigBlueButtonManager", bigBlueButtonManager);
		ReflectionTestUtils.setField(sut, "bigBlueButtonMeetingDao", bigBlueButtonMeetingDao);
		registry = new SimpleMeterRegistry();
		sut.bindTo(registry);
	}
	
	@Test
	public void shouldNotAskServersIfModuleDisabled() {
		when(bigBlueButtonModule.isEnabled()).thenReturn(false);
		
		sut.refreshCache();
		
		verify(bigBlueButtonManager, never()).getRunningStatistics();
		verify(bigBlueButtonMeetingDao, never()).countPermanentMeetings();
		verify(bigBlueButtonMeetingDao, never()).countDatedMeetingsOpenAt(any());
		assertThat(runningMeetings("dated").value()).isNaN();
		assertThat(openMeetings("permanent")).isNaN();
		assertThat(openMeetings("dated")).isNaN();
	}
	
	@Test
	public void shouldReportOpenMeetings() {
		when(bigBlueButtonModule.isEnabled()).thenReturn(true);
		when(bigBlueButtonModule.isPermanentMeetingEnabled()).thenReturn(true);
		when(bigBlueButtonMeetingDao.countPermanentMeetings()).thenReturn(5L);
		when(bigBlueButtonMeetingDao.countDatedMeetingsOpenAt(any())).thenReturn(3L);
		
		sut.refreshCache();
		
		assertThat(openMeetings("permanent")).isEqualTo(5);
		assertThat(openMeetings("dated")).isEqualTo(3);
	}
	
	@Test
	public void shouldNotCountPermanentMeetingsIfDisabled() {
		when(bigBlueButtonModule.isEnabled()).thenReturn(true);
		when(bigBlueButtonModule.isPermanentMeetingEnabled()).thenReturn(false);
		when(bigBlueButtonMeetingDao.countPermanentMeetings()).thenReturn(5L);
		
		sut.refreshCache();
		
		assertThat(openMeetings("permanent")).isZero();
	}
	
	@Test
	public void shouldGiveNaNIfOpenMeetingsQueryFails() {
		when(bigBlueButtonModule.isEnabled()).thenReturn(true);
		when(bigBlueButtonModule.isPermanentMeetingEnabled()).thenReturn(true);
		when(bigBlueButtonMeetingDao.countPermanentMeetings()).thenReturn(5L);
		when(bigBlueButtonMeetingDao.countDatedMeetingsOpenAt(any())).thenThrow(new IllegalStateException("Test"));
		
		sut.refreshCache();
		
		assertThat(openMeetings("permanent")).isNaN();
		assertThat(openMeetings("dated")).isNaN();
		assertThat(registry.get("openolat.metrics.query").tags("query", "bigbluebutton_open_meetings", "result", "failure").timer().count()).isEqualTo(1);
	}
	
	@Test
	public void shouldReportRunningMeetings() {
		when(bigBlueButtonModule.isEnabled()).thenReturn(true);
		when(bigBlueButtonManager.getRunningStatistics()).thenReturn(new BigBlueButtonRunningStatistics(2, 1, 30, 1, 12, 100, 2, 0));
		
		sut.refreshCache();
		
		assertThat(runningMeetings("permanent").value()).isEqualTo(1);
		assertThat(runningMeetings("dated").value()).isEqualTo(1);
		assertThat(registry.get("openolat.bigbluebutton.attendees").gauge().value()).isEqualTo(30);
		assertThat(registry.get("openolat.bigbluebutton.recordings").gauge().value()).isEqualTo(1);
		assertThat(registry.get("openolat.bigbluebutton.videos").gauge().value()).isEqualTo(12);
		assertThat(registry.get("openolat.bigbluebutton.max.users").gauge().value()).isEqualTo(100);
		assertThat(registry.get("openolat.bigbluebutton.servers").tag("status", "available").gauge().value()).isEqualTo(2);
		assertThat(registry.get("openolat.bigbluebutton.servers").tag("status", "unavailable").gauge().value()).isZero();
	}
	
	@Test
	public void shouldReportPartialSumsIfOneServerIsDown() {
		when(bigBlueButtonModule.isEnabled()).thenReturn(true);
		when(bigBlueButtonManager.getRunningStatistics()).thenReturn(new BigBlueButtonRunningStatistics(1, 0, 10, 0, 4, 50, 1, 1));
		
		sut.refreshCache();
		
		assertThat(runningMeetings("dated").value()).isEqualTo(1);
		assertThat(registry.get("openolat.bigbluebutton.servers").tag("status", "unavailable").gauge().value()).isEqualTo(1);
	}
	
	@Test
	public void shouldGiveNaNIfAllServersAreDown() {
		when(bigBlueButtonModule.isEnabled()).thenReturn(true);
		when(bigBlueButtonManager.getRunningStatistics()).thenReturn(new BigBlueButtonRunningStatistics(0, 0, 0, 0, 0, 0, 0, 2));
		
		sut.refreshCache();
		
		assertThat(runningMeetings("dated").value()).isNaN();
		assertThat(registry.get("openolat.bigbluebutton.attendees").gauge().value()).isNaN();
		assertThat(registry.get("openolat.bigbluebutton.servers").tag("status", "available").gauge().value()).isZero();
		assertThat(registry.get("openolat.bigbluebutton.servers").tag("status", "unavailable").gauge().value()).isEqualTo(2);
	}
	
	@Test
	public void shouldReportZeroWithoutEnabledServers() {
		when(bigBlueButtonModule.isEnabled()).thenReturn(true);
		when(bigBlueButtonManager.getRunningStatistics()).thenReturn(new BigBlueButtonRunningStatistics(0, 0, 0, 0, 0, 0, 0, 0));
		
		sut.refreshCache();
		
		assertThat(runningMeetings("dated").value()).isZero();
	}
	
	@Test
	public void shouldGiveNaNIfStatisticsThrow() {
		when(bigBlueButtonModule.isEnabled()).thenReturn(true);
		when(bigBlueButtonManager.getRunningStatistics()).thenReturn(new BigBlueButtonRunningStatistics(2, 1, 30, 1, 12, 100, 2, 0));
		sut.refreshCache();
		when(bigBlueButtonManager.getRunningStatistics()).thenThrow(new IllegalStateException("Test"));
		
		sut.refreshCache();
		
		assertThat(runningMeetings("dated").value()).isNaN();
		assertThat(registry.get("openolat.metrics.query").tags("query", "bigbluebutton_running_meetings", "result", "failure").timer().count()).isEqualTo(1);
	}
	
	private Gauge runningMeetings(String type) {
		return registry.get("openolat.bigbluebutton.running.meetings").tag("type", type).gauge();
	}
	
	private double openMeetings(String type) {
		return registry.get("openolat.bigbluebutton.open.meetings").tag("type", type).gauge().value();
	}
}
