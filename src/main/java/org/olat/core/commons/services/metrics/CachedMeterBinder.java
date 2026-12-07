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

import java.time.Duration;

import io.micrometer.core.instrument.binder.MeterBinder;

/**
 * A binder with expensive values, for example count queries. A scrape never waits
 * for them: it reads the values in memory and starts an asynchronous refresh
 * if they are older than the maximum age.
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public interface CachedMeterBinder extends MeterBinder {
	
	/**
	 * @return The value of the label group of openolat_metrics_refresh_timestamp_seconds
	 */
	String getGroup();
	
	Duration getMaxAge();
	
	void refreshCache();
	
}
