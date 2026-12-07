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
package org.olat.core.commons.services.ai.manager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.AiSPI;
import org.olat.core.configuration.ConfigFact;
import org.olat.core.configuration.ConfigFactProvider;
import org.olat.modules.taxonomy.matching.TaxonomyMatchingModule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Component
public class AiConfigFactProvider implements ConfigFactProvider {
	
	@Autowired
	private AiModule aiModule;
	@Autowired
	private TaxonomyMatchingModule taxonomyMatchingModule;
	
	@Override
	public String getTopic() {
		return "ai";
	}
	
	@Override
	public List<ConfigFact> getFacts() {
		List<ConfigFact> facts = new ArrayList<>(aiModule.getSpringProviders().stream()
				.map(spi -> ConfigFact.of("provider." + spi.getId().toLowerCase(Locale.ROOT), spi.isEnabled()))
				.toList());
		facts.add(ConfigFact.of("provider.generic", aiModule.getGenericAiSPI().getInstances().stream().filter(AiSPI::isEnabled).count()));
		addFeature(facts, "mcquestion", aiModule.isMCQuestionGeneratorEnabled(), aiModule.getMCGeneratorModel());
		addFeature(facts, "imagedescription", aiModule.isImageDescriptionGeneratorEnabled(), aiModule.getImgDescModel());
		addFeature(facts, "taxonomymatching", taxonomyMatchingModule.isEnabled(), taxonomyMatchingModule.getModel());
		addFeature(facts, "essaygeneration", aiModule.isEssayGenerationEnabled(), aiModule.getEssayGenerationModel());
		addFeature(facts, "essaygrading", aiModule.isEssayGradingEnabled(), aiModule.getEssayGradingModel());
		return facts;
	}
	
	private static void addFeature(List<ConfigFact> facts, String feature, boolean enabled, String model) {
		facts.add(ConfigFact.of(feature + ".enabled", enabled));
		facts.add(ConfigFact.of(feature + ".model", model));
	}
}
