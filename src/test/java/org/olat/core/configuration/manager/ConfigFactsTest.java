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
package org.olat.core.configuration.manager;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.Test;
import org.olat.core.configuration.ConfigFact;
import org.olat.core.configuration.ConfigFactProvider;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/**
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class ConfigFactsTest extends OlatTestCase {
	
	@Autowired
	private ConfigReportService configReportService;
	
	@Test
	public void shouldReportTopics() {
		Map<String, List<ConfigFact>> facts = configReportService.getReport().facts();
		
		assertThat(facts).containsKeys("ai", "authentication", "i18n", "qpool");
		assertThat(facts.get("authentication")).extracting(ConfigFact::name).contains("provider.olat", "oauth.generic");
		assertThat(facts.get("i18n")).extracting(ConfigFact::name).contains("default");
		assertThat(facts.get("qpool")).extracting(ConfigFact::name).containsExactly("review.process");
	}
	
	@Test
	public void shouldReportFiveAiFeatures() {
		List<String> featureFacts = configReportService.getReport().facts().get("ai").stream()
				.map(ConfigFact::name)
				.filter(name -> !name.startsWith("provider."))
				.toList();
				
		assertThat(featureFacts).containsExactlyInAnyOrder(
				"mcquestion.enabled", "mcquestion.model",
				"imagedescription.enabled", "imagedescription.model",
				"taxonomymatching.enabled", "taxonomymatching.model",
				"essaygeneration.enabled", "essaygeneration.model",
				"essaygrading.enabled", "essaygrading.model");
	}
	
	@Test
	public void shouldUseCodeNamesOnly() {
		List<String> names = configReportService.getReport().facts().values().stream()
				.flatMap(List::stream)
				.map(ConfigFact::name)
				.toList();
				
		assertThat(names).isNotEmpty().allMatch(name -> name.matches("[a-z0-9._-]+"));
	}
	
	@Test
	public void shouldReportGenericProvidersAsCount() {
		Map<String, List<ConfigFact>> facts = configReportService.getReport().facts();
		
		assertThat(facts.get("ai")).filteredOn(fact -> "provider.generic".equals(fact.name()))
				.extracting(ConfigFact::value)
				.singleElement()
				.isInstanceOf(Long.class);
		assertThat(facts.get("authentication")).filteredOn(fact -> "oauth.generic".equals(fact.name()))
				.extracting(ConfigFact::value)
				.singleElement()
				.isInstanceOf(Long.class);
		assertThat(facts.get("ai")).extracting(ConfigFact::name).noneMatch(name -> name.startsWith("provider.generic_"));
	}
	
	@Test
	public void shouldHaveUniqueNamesPerTopic() {
		configReportService.getReport().facts().forEach((topic, facts) ->
				assertThat(facts).extracting(ConfigFact::name).as(topic).doesNotHaveDuplicates());
	}
	
	@Test
	public void shouldSkipFailingProvider() throws Exception {
		Object providers = ReflectionTestUtils.getField(configReportService, "factProviders");
		try {
			ReflectionTestUtils.setField(configReportService, "factProviders", List.of(
					provider("broken", null),
					provider("test", List.of(ConfigFact.of("same", true))),
					provider("test", List.of(ConfigFact.of("same", false)))));
			Map<String, List<ConfigFact>> facts = configReportService.getReport().facts();
			
			assertThat(facts).doesNotContainKey("broken");
			assertThat(facts.get("test")).extracting(ConfigFact::name).containsExactly("same", "same");
		} finally {
			ReflectionTestUtils.setField(configReportService, "factProviders", providers);
		}
	}
	
	@Test
	public void shouldWriteFactsAsJson() throws Exception {
		ByteArrayOutputStream json = new ByteArrayOutputStream();
		configReportService.writeJson(json);
		
		assertThat(json.toString(StandardCharsets.UTF_8))
				.contains("\"facts\":{")
				.contains("{\"name\":\"review.process\",\"value\":");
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
