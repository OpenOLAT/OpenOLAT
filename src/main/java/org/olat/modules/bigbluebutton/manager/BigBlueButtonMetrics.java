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

import java.time.Duration;
import java.util.Date;
import java.util.function.ToLongFunction;

import org.olat.core.commons.services.metrics.AbstractCachedMetrics;
import org.olat.modules.bigbluebutton.BigBlueButtonManager;
import org.olat.modules.bigbluebutton.BigBlueButtonModule;
import org.olat.modules.bigbluebutton.model.BigBlueButtonRunningStatistics;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The online meetings of this instance running on the BigBlueButton servers, and
 * the online meetings open for joining now, from the database. A permanent meeting
 * is open while permanent meetings are enabled, a dated meeting from its start minus
 * the lead time to its end plus the follow-up time, a missing date does not limit it.
 * Nothing is asked if the module is off.
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Component
public class BigBlueButtonMetrics extends AbstractCachedMetrics {
	
	private static final String PERMANENT = "permanent";
	private static final String DATED = "dated";
	
	private volatile BigBlueButtonRunningStatistics statistics;
	private volatile double permanentOpenMeetings = Double.NaN;
	private volatile double datedOpenMeetings = Double.NaN;
	
	@Autowired
	private BigBlueButtonMeetingDAO bigBlueButtonMeetingDao;
	@Autowired
	private BigBlueButtonModule bigBlueButtonModule;
	@Autowired
	private BigBlueButtonManager bigBlueButtonManager;
	
	@Override
	public String getGroup() {
		return "bigbluebutton";
	}
	
	@Override
	public Duration getMaxAge() {
		return Duration.ofMinutes(1);
	}
	
	@Override
	protected void bindMeters(MeterRegistry registry) {
		registerRunningMeetings(registry, PERMANENT, BigBlueButtonRunningStatistics::permanentMeetings);
		registerRunningMeetings(registry, DATED, current -> current.meetings() - current.permanentMeetings());
		register(registry, "attendees", "Attendees of the running meetings", BigBlueButtonRunningStatistics::attendees);
		register(registry, "recordings", "Running meetings with recording", BigBlueButtonRunningStatistics::recordings);
		register(registry, "videos", "Videos of the running meetings", BigBlueButtonRunningStatistics::videos);
		register(registry, "max.users", "Maximum number of users of the running meetings", BigBlueButtonRunningStatistics::maxUsers);
		Gauge.builder("openolat.bigbluebutton.open.meetings", this, metrics -> metrics.permanentOpenMeetings)
				.description(cached("Online meetings open for joining now"))
				.tag("type", PERMANENT)
				.register(registry);
		Gauge.builder("openolat.bigbluebutton.open.meetings", this, metrics -> metrics.datedOpenMeetings)
				.description(cached("Online meetings open for joining now"))
				.tag("type", DATED)
				.register(registry);
		Gauge.builder("openolat.bigbluebutton.servers", this, metrics -> metrics.getServers(BigBlueButtonRunningStatistics::serversAvailable))
				.description(cached("Enabled BigBlueButton servers by status of their last answer"))
				.tag("status", "available")
				.register(registry);
		Gauge.builder("openolat.bigbluebutton.servers", this, metrics -> metrics.getServers(BigBlueButtonRunningStatistics::serversUnavailable))
				.description(cached("Enabled BigBlueButton servers by status of their last answer"))
				.tag("status", "unavailable")
				.register(registry);
	}
	
	private void registerRunningMeetings(MeterRegistry registry, String type, ToLongFunction<BigBlueButtonRunningStatistics> value) {
		Gauge.builder("openolat.bigbluebutton.running.meetings", this, metrics -> metrics.getMeetingsValue(value))
				.description(cached("Online meetings running on the BigBlueButton servers"))
				.tag("type", type)
				.register(registry);
	}
	
	private void register(MeterRegistry registry, String name, String description, ToLongFunction<BigBlueButtonRunningStatistics> value) {
		Gauge.builder("openolat.bigbluebutton." + name, this, metrics -> metrics.getMeetingsValue(value))
				.description(cached(description))
				.register(registry);
	}
	
	/**
	 * The sums cover the servers that answered. If no enabled server answered, they are unknown.
	 */
	private double getMeetingsValue(ToLongFunction<BigBlueButtonRunningStatistics> value) {
		BigBlueButtonRunningStatistics current = statistics;
		if (current == null || (current.serversAvailable() == 0 && current.serversUnavailable() > 0)) {
			return Double.NaN;
		}
		return value.applyAsLong(current);
	}
	
	private double getServers(ToLongFunction<BigBlueButtonRunningStatistics> value) {
		BigBlueButtonRunningStatistics current = statistics;
		return current == null ? Double.NaN : value.applyAsLong(current);
	}
	
	@Override
	public void refreshCache() {
		if (bigBlueButtonModule.isEnabled()) {
			refresh("bigbluebutton_running_meetings", () -> statistics = bigBlueButtonManager.getRunningStatistics(),
					() -> statistics = null);
			refresh("bigbluebutton_open_meetings", this::refreshOpenMeetings, this::clearOpenMeetings);
		} else {
			statistics = null;
			clearOpenMeetings();
		}
	}
	
	private void refreshOpenMeetings() {
		permanentOpenMeetings = bigBlueButtonModule.isPermanentMeetingEnabled() ? bigBlueButtonMeetingDao.countPermanentMeetings() : 0;
		datedOpenMeetings = bigBlueButtonMeetingDao.countDatedMeetingsOpenAt(new Date());
	}
	
	private void clearOpenMeetings() {
		permanentOpenMeetings = Double.NaN;
		datedOpenMeetings = Double.NaN;
	}
}
