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

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.Test;
import org.olat.core.configuration.ConfigFact;
import org.olat.core.configuration.ConfigFactProvider;
import org.olat.core.configuration.manager.ConfigReportService;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

import io.prometheus.metrics.expositionformats.OpenMetricsTextFormatWriter;

/**
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class ConfigReportMetricsWriterTest extends OlatTestCase {
	
	@Autowired
	private ConfigReportService configReportService;
	@Autowired
	private ConfigReportMetricsWriter sut;
	
	@Test
	public void shouldWriteParameters() throws Exception {
		String metrics = write();
		
		assertThat(metrics)
				.contains("openolat_config_value{key=\"vc.bigbluebutton.groups\",module=\"bigbluebutton\"}")
				.contains("openolat_config_info{key=\"vc.bigbluebutton.recording.handler.id\",module=\"bigbluebutton\",value=\"")
				.endsWith("# EOF\n");
	}
	
	@Test
	public void shouldWriteFacts() throws Exception {
		String metrics = write();
		
		assertThat(metrics)
				.contains("openolat_config_fact{name=\"review.process\",topic=\"qpool\"}")
				.contains("openolat_config_fact_text_info{name=\"default\",topic=\"i18n\",value=\"")
				.endsWith("# EOF\n");
	}
	
	@Test
	public void shouldWriteDuplicateFactOnce() throws Exception {
		Object providers = ReflectionTestUtils.getField(configReportService, "factProviders");
		try {
			ReflectionTestUtils.setField(configReportService, "factProviders", List.of(
					provider("test", List.of(ConfigFact.of("same", true))),
					provider("test", List.of(ConfigFact.of("same", false)))));
			
			assertThat(write())
					.containsOnlyOnce("openolat_config_fact{name=\"same\",topic=\"test\"}")
					.endsWith("# EOF\n");
		} finally {
			ReflectionTestUtils.setField(configReportService, "factProviders", providers);
		}
	}
	
	private String write() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		sut.write(out, OpenMetricsTextFormatWriter.CONTENT_TYPE);
		return out.toString(StandardCharsets.UTF_8);
	}
	
	private static ConfigFactProvider provider(String topic, List<ConfigFact> facts) {
		return new ConfigFactProvider() {
			
			@Override
			public String getTopic() {
				return topic;
			}
			
			@Override
			public List<ConfigFact> getFacts() {
				if (facts == null) {
					throw new IllegalStateException("Test");
				}
				return facts;
			}
		};
	}
}
