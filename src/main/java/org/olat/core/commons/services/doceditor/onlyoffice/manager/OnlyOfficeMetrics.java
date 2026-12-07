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
package org.olat.core.commons.services.doceditor.onlyoffice.manager;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.olat.core.commons.services.doceditor.DocEditor.Mode;
import org.olat.core.commons.services.doceditor.manager.AccessDAO;
import org.olat.core.commons.services.doceditor.onlyoffice.OnlyOfficeEditor;
import org.olat.core.commons.services.metrics.AbstractCachedMetrics;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.MultiGauge.Row;
import io.micrometer.core.instrument.Tags;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Component
public class OnlyOfficeMetrics extends AbstractCachedMetrics {
	
	private MultiGauge openDocuments;
	
	@Autowired
	private AccessDAO accessDao;
	
	@Override
	public String getGroup() {
		return "onlyoffice";
	}
	
	@Override
	public Duration getMaxAge() {
		return Duration.ofMinutes(1);
	}
	
	@Override
	protected void bindMeters(MeterRegistry registry) {
		openDocuments = MultiGauge.builder("openolat.onlyoffice.open.documents")
				.description(cached("Documents open in ONLYOFFICE by mode"))
				.register(registry);
	}
	
	@Override
	public void refreshCache() {
		refresh("onlyoffice_open_documents", this::refreshOpenDocuments, clear(openDocuments));
	}
	
	private void refreshOpenDocuments() {
		Map<Mode, Long> counts = accessDao.getAccessCountByMode(OnlyOfficeEditor.TYPE);
		register(openDocuments, List.of(
				Row.of(Tags.of("mode", "read"), counts.getOrDefault(Mode.VIEW, 0L)),
				Row.of(Tags.of("mode", "write"), counts.getOrDefault(Mode.EDIT, 0L))));
	}
}
